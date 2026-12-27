package com.example.room

import android.content.Context
import com.example.R
import com.example.model.DeliveryEvent
import com.example.model.DeliveryRecord
import com.example.model.InningsSnapshot
import com.example.model.RoomCodeGenerator
import com.example.model.RoomMemberInfo
import com.example.model.RoomPlayerEntry
import com.example.model.RoomSnapshot
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

data class CloudRoomData(
    val roomCode: String,
    val hostUid: String,
    val hostName: String,
    val openScoring: Boolean,
    val active: Boolean,
    val controllerUids: List<String>,
    val memberUids: List<String>,
    val updatedByUid: String,
    val updatedByName: String,
    val version: Long,
    val updatedAt: Timestamp?,
    val snapshot: RoomSnapshot
)

data class CloudRoomSummary(
    val roomCode: String,
    val matchTitle: String,
    val totalRuns: Int,
    val wickets: Int,
    val oversFormatted: String,
    val isHost: Boolean,
    val active: Boolean
)

class CloudRoomRepository(
    private val db: FirebaseFirestore?,
    private val auth: FirebaseAuth? = safeAuth()
) {
    constructor(context: Context) : this(
        db = safeFirestore(context),
        auth = safeAuth(context)
    )

    val isAvailable: Boolean
        get() = db != null && auth != null

    private fun requireDb(): FirebaseFirestore {
        return db
            ?: throw IllegalStateException("Online Cloud Rooms require Firebase config (google-services.json). Use Local Wi-Fi Rooms instead.")
    }

    private fun requireUserId(): String {
        val firebaseAuth = auth
            ?: throw IllegalStateException("Online Cloud Rooms require Firebase config (google-services.json). Use Local Wi-Fi Rooms instead.")
        return firebaseAuth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to use Online Cloud Rooms.")
    }

    private fun currentDisplayName(): String {
        val raw = auth?.currentUser?.displayName?.trim()
        return if (!raw.isNullOrBlank()) raw.take(60) else "Player"
    }

    suspend fun createRoom(initialSnapshot: RoomSnapshot): Result<String> {
        var roomPath = "rooms"
        return try {
            val firestore = requireDb()
            val uid = requireUserId()
            val name = currentDisplayName()
            val code = findUnusedCode()
            val docRef = firestore.collection("rooms").document(code)
            roomPath = docRef.path

            val payload = buildSnapshotFields(initialSnapshot).toMutableMap()
            payload["hostUid"] = uid
            payload["hostName"] = name
            payload["openScoring"] = false
            payload["active"] = true
            payload["controllerUids"] = listOf(uid)
            payload["memberUids"] = listOf(uid)
            payload["updatedByUid"] = uid
            payload["updatedByName"] = name
            payload["version"] = 1L
            payload["createdAt"] = FieldValue.serverTimestamp()
            payload["updatedAt"] = FieldValue.serverTimestamp()

            docRef.set(payload).await()

            val memberDoc = docRef.collection("members").document(uid)
            memberDoc.set(
                mapOf(
                    "displayName" to name,
                    "hostUid" to uid,
                    "canScore" to true,
                    "joinedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, roomPath)
            Result.failure(e)
        }
    }

    suspend fun joinRoom(rawCode: String): Result<CloudRoomData> {
        val code = RoomCodeGenerator.normalize(rawCode)
        if (code.length < 4) {
            return Result.failure(IllegalArgumentException("Enter a valid room code (4-10 letters/numbers)."))
        }
        val path = "rooms/$code"
        return try {
            val firestore = requireDb()
            val uid = requireUserId()
            val name = currentDisplayName()
            val docRef = firestore.collection("rooms").document(code)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                return Result.failure(IllegalStateException("Room $code not found."))
            }
            val room = parseRoomSnapshot(snap)
                ?: return Result.failure(IllegalStateException("Room $code data could not be read."))
            if (!room.active) {
                return Result.failure(IllegalStateException("Room $code has ended."))
            }

            // Add self to memberUids if not already present (matches Action 3 in firestore.rules)
            if (uid !in room.memberUids && room.memberUids.size < 50) {
                docRef.update(
                    mapOf(
                        "memberUids" to FieldValue.arrayUnion(uid),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            // Create or refresh own member doc (canScore forced to match hostUid check on create)
            val memberRef = docRef.collection("members").document(uid)
            val existingMember = memberRef.get().await()
            if (!existingMember.exists()) {
                memberRef.set(
                    mapOf(
                        "displayName" to name,
                        "hostUid" to room.hostUid,
                        "canScore" to (uid == room.hostUid),
                        "joinedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                memberRef.update(
                    mapOf(
                        "displayName" to name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            Result.success(room)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun pushMatchState(
        roomCode: String,
        snapshot: RoomSnapshot,
        nextVersion: Long
    ): Result<Unit> {
        val code = RoomCodeGenerator.normalize(roomCode)
        val path = "rooms/$code"
        return try {
            val firestore = requireDb()
            val uid = requireUserId()
            val name = currentDisplayName()
            val updates = buildSnapshotFields(snapshot).toMutableMap()
            updates["updatedByUid"] = uid
            updates["updatedByName"] = name
            updates["version"] = nextVersion.coerceIn(1L, 1_000_000L)
            updates["updatedAt"] = FieldValue.serverTimestamp()

            firestore.collection("rooms").document(code).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setOpenScoring(
        roomCode: String,
        openScoring: Boolean,
        nextVersion: Long
    ): Result<Unit> {
        val code = RoomCodeGenerator.normalize(roomCode)
        val path = "rooms/$code"
        return try {
            val firestore = requireDb()
            val uid = requireUserId()
            firestore.collection("rooms").document(code).update(
                mapOf(
                    "openScoring" to openScoring,
                    "updatedByUid" to uid,
                    "updatedByName" to currentDisplayName(),
                    "version" to nextVersion.coerceIn(1L, 1_000_000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setMemberCanScore(
        roomCode: String,
        memberUid: String,
        canScore: Boolean,
        nextVersion: Long
    ): Result<Unit> {
        val code = RoomCodeGenerator.normalize(roomCode)
        val path = "rooms/$code/members/$memberUid"
        return try {
            val firestore = requireDb()
            val uid = requireUserId()
            val roomRef = firestore.collection("rooms").document(code)
            val memberRef = roomRef.collection("members").document(memberUid)

            memberRef.update(
                mapOf(
                    "canScore" to canScore,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val controllerOp = if (canScore) FieldValue.arrayUnion(memberUid) else FieldValue.arrayRemove(memberUid)
            roomRef.update(
                mapOf(
                    "controllerUids" to controllerOp,
                    "updatedByUid" to uid,
                    "updatedByName" to currentDisplayName(),
                    "version" to nextVersion.coerceIn(1L, 1_000_000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun leaveRoom(roomCode: String, isHost: Boolean): Result<Unit> {
        val code = RoomCodeGenerator.normalize(roomCode)
        val path = "rooms/$code"
        return try {
            val firestore = db ?: return Result.success(Unit)
            val uid = auth?.currentUser?.uid ?: return Result.success(Unit)
            val roomRef = firestore.collection("rooms").document(code)
            if (isHost) {
                roomRef.update(
                    mapOf(
                        "active" to false,
                        "updatedByUid" to uid,
                        "updatedByName" to currentDisplayName(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                roomRef.update(
                    mapOf(
                        "memberUids" to FieldValue.arrayRemove(uid),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                roomRef.collection("members").document(uid).delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeRoom(roomCode: String): Flow<CloudRoomData?> {
        val firestore = db ?: return emptyFlow()
        val code = RoomCodeGenerator.normalize(roomCode)
        val path = "rooms/$code"
        return firestore.collection("rooms").document(code)
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) null else parseRoomSnapshot(snapshot)
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth?.currentUser != null) {
                    handleFirestoreError(fsError ?: error, OperationType.GET, path)
                }
                throw error
            }
    }

    fun observeMembersForHost(roomCode: String, hostUid: String): Flow<List<RoomMemberInfo>> {
        val firestore = db ?: return emptyFlow()
        val code = RoomCodeGenerator.normalize(roomCode)
        val path = "rooms/$code/members"
        return firestore.collection("rooms").document(code).collection("members")
            .whereEqualTo("hostUid", hostUid)
            .snapshots()
            .map { querySnap ->
                querySnap.documents.map { doc ->
                    RoomMemberInfo(
                        id = doc.id,
                        displayName = doc.getString("displayName") ?: "Player",
                        canScore = doc.getBoolean("canScore") ?: false,
                        isHost = doc.id == hostUid
                    )
                }.sortedByDescending { it.isHost }
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth?.currentUser?.uid == hostUid) {
                    handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                }
                throw error
            }
    }

    fun observeMyRooms(uid: String): Flow<List<CloudRoomSummary>> {
        val firestore = db ?: return emptyFlow()
        val path = "rooms"
        return firestore.collection("rooms")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { querySnap ->
                querySnap.documents.mapNotNull { doc ->
                    val data = parseRoomSnapshot(doc) ?: return@mapNotNull null
                    val runs = data.snapshot.deliveries.sumOf { it.runsAdded }
                    val wkts = data.snapshot.deliveries.count { it.isWicket }
                    val legal = data.snapshot.deliveries.count { it.isLegalBall }
                    CloudRoomSummary(
                        roomCode = data.roomCode,
                        matchTitle = data.snapshot.matchTitle,
                        totalRuns = runs,
                        wickets = wkts,
                        oversFormatted = "${legal / 6}.${legal % 6}",
                        isHost = data.hostUid == uid,
                        active = data.active
                    )
                }.sortedByDescending { it.active }
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                if (auth?.currentUser?.uid == uid) {
                    handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                }
                throw error
            }
    }

    private suspend fun findUnusedCode(): String {
        val firestore = requireDb()
        repeat(5) {
            val candidate = RoomCodeGenerator.generate(6)
            val existing = firestore.collection("rooms").document(candidate).get().await()
            if (!existing.exists()) return candidate
        }
        return RoomCodeGenerator.generate(7)
    }

    companion object {
        private fun safeAuth(context: Context? = null): FirebaseAuth? {
            return runCatching {
                if (context != null && FirebaseApp.getApps(context.applicationContext).isEmpty()) {
                    return null
                }
                Firebase.auth
            }.getOrNull()
        }

        private fun safeFirestore(context: Context): FirebaseFirestore? {
            return runCatching {
                val appContext = context.applicationContext
                if (FirebaseApp.getApps(appContext).isEmpty()) return null
                val dbId = appContext.getString(R.string.firestore_database_id)
                FirebaseFirestore.getInstance(dbId)
            }.getOrNull()
        }
    }

    private fun buildSnapshotFields(snapshot: RoomSnapshot): Map<String, Any?> {
        val deliveryMaps = snapshot.deliveries.takeLast(600).map { d ->
            mapOf(
                "e" to d.event.name,
                "r" to d.runsAdded.toLong(),
                "s" to d.strikerName.take(40),
                "ns" to d.nonStrikerName.take(40),
                "b" to d.bowlerName.take(40),
                "out" to d.dismissedBatterName.take(40)
            )
        }
        val playerMaps = snapshot.players.take(40).map { p ->
            mapOf(
                "name" to p.name.take(40),
                "team" to if (p.team == "B") "B" else "A"
            )
        }
        return mapOf(
            "matchTitle" to snapshot.matchTitle.trim().ifBlank { "Turf Match 1" }.take(80),
            "deliveries" to deliveryMaps,
            "targetRuns" to snapshot.targetRuns?.toLong(),
            "totalOversLimit" to snapshot.totalOversLimit?.toLong(),
            "wideAddsExtra" to snapshot.wideAddsExtra,
            "noBallAddsExtra" to snapshot.noBallAddsExtra,
            "trackPlayers" to snapshot.trackPlayers,
            "battingTeam" to if (snapshot.battingTeam == "B") "B" else "A",
            "teamAName" to snapshot.teamAName.trim().ifBlank { "Team A" }.take(40),
            "teamBName" to snapshot.teamBName.trim().ifBlank { "Team B" }.take(40),
            "teamAMaxPlayers" to snapshot.teamAMaxPlayers.coerceIn(2, 15).toLong(),
            "teamBMaxPlayers" to snapshot.teamBMaxPlayers.coerceIn(2, 15).toLong(),
            "strikerName" to snapshot.strikerName.trim().take(40),
            "nonStrikerName" to snapshot.nonStrikerName.trim().take(40),
            "bowlerName" to snapshot.bowlerName.trim().take(40),
            "players" to playerMaps,
            "inningsNumber" to (if (snapshot.inningsNumber == 2) 2L else 1L),
            "firstInnings" to snapshot.firstInnings?.toFirestoreMap()
        )
    }

    private fun parseRoomSnapshot(doc: DocumentSnapshot): CloudRoomData? {
        val data = doc.data ?: return null
        val hostUid = data["hostUid"] as? String ?: return null
        val hostName = data["hostName"] as? String ?: "Host"
        val openScoring = data["openScoring"] as? Boolean ?: false
        val active = data["active"] as? Boolean ?: true
        val controllerUids = (data["controllerUids"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
        val memberUids = (data["memberUids"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
        val updatedByUid = data["updatedByUid"] as? String ?: hostUid
        val updatedByName = data["updatedByName"] as? String ?: hostName
        val version = (data["version"] as? Number)?.toLong() ?: 1L
        val updatedAt = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

        val deliveriesRaw = data["deliveries"] as? List<*> ?: emptyList<Any>()
        val deliveries = deliveriesRaw.mapNotNull { entry ->
            val map = entry as? Map<*, *> ?: return@mapNotNull null
            val evName = map["e"] as? String ?: return@mapNotNull null
            val ev = DeliveryEvent.entries.firstOrNull { it.name == evName } ?: return@mapNotNull null
            DeliveryRecord(
                event = ev,
                runsAdded = (map["r"] as? Number)?.toInt() ?: ev.defaultRuns,
                strikerName = map["s"] as? String ?: "",
                nonStrikerName = map["ns"] as? String ?: "",
                bowlerName = map["b"] as? String ?: "",
                dismissedBatterName = map["out"] as? String ?: ""
            )
        }

        val playersRaw = data["players"] as? List<*> ?: emptyList<Any>()
        val players = playersRaw.mapNotNull { entry ->
            val map = entry as? Map<*, *> ?: return@mapNotNull null
            val name = (map["name"] as? String)?.trim().orEmpty()
            if (name.isBlank()) return@mapNotNull null
            RoomPlayerEntry(
                name = name.take(40),
                team = if (map["team"] == "B") "B" else "A"
            )
        }

        val snapshot = RoomSnapshot(
            matchTitle = (data["matchTitle"] as? String)?.ifBlank { "Turf Match 1" } ?: "Turf Match 1",
            deliveries = deliveries,
            targetRuns = (data["targetRuns"] as? Number)?.toInt(),
            totalOversLimit = (data["totalOversLimit"] as? Number)?.toInt(),
            wideAddsExtra = data["wideAddsExtra"] as? Boolean ?: true,
            noBallAddsExtra = data["noBallAddsExtra"] as? Boolean ?: true,
            trackPlayers = data["trackPlayers"] as? Boolean ?: false,
            battingTeam = if (data["battingTeam"] == "B") "B" else "A",
            teamAName = (data["teamAName"] as? String)?.ifBlank { "Team A" } ?: "Team A",
            teamBName = (data["teamBName"] as? String)?.ifBlank { "Team B" } ?: "Team B",
            teamAMaxPlayers = ((data["teamAMaxPlayers"] as? Number)?.toInt() ?: 7).coerceIn(2, 15),
            teamBMaxPlayers = ((data["teamBMaxPlayers"] as? Number)?.toInt() ?: 7).coerceIn(2, 15),
            strikerName = data["strikerName"] as? String ?: "",
            nonStrikerName = data["nonStrikerName"] as? String ?: "",
            bowlerName = data["bowlerName"] as? String ?: "",
            players = players,
            inningsNumber = if ((data["inningsNumber"] as? Number)?.toInt() == 2) 2 else 1,
            firstInnings = InningsSnapshot.fromFirestoreMap(data["firstInnings"] as? Map<*, *>)
        )

        return CloudRoomData(
            roomCode = doc.id,
            hostUid = hostUid,
            hostName = hostName,
            openScoring = openScoring,
            active = active,
            controllerUids = controllerUids,
            memberUids = memberUids,
            updatedByUid = updatedByUid,
            updatedByName = updatedByName,
            version = version,
            updatedAt = updatedAt,
            snapshot = snapshot
        )
    }
}
