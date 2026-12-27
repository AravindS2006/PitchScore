package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.model.ActiveRoomSession
import com.example.model.DiscoveredLocalRoom
import com.example.model.RoomCodeGenerator
import com.example.model.RoomMemberInfo
import com.example.model.RoomRole
import com.example.model.RoomSnapshot
import com.example.model.RoomTransport
import com.example.room.CloudRoomRepository
import com.example.room.CloudRoomSummary
import com.example.room.LocalNetworkUtils
import com.example.room.LocalWifiNsdHelper
import com.example.room.LocalWifiRoomClient
import com.example.room.LocalWifiRoomServer
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val ROOM_VM_TAG = "RoomViewModel"

class RoomViewModel(
    private val cloudRepository: CloudRoomRepository,
    private val nsdHelper: LocalWifiNsdHelper,
    private val auth: FirebaseAuth? = runCatching { Firebase.auth }.getOrNull(),
    private val fontBytesProvider: ((String) -> ByteArray?)? = null
) : ViewModel() {

    private val _currentUser = MutableStateFlow<FirebaseUser?>(auth?.currentUser)
    val currentUser: StateFlow<FirebaseUser?> = _currentUser.asStateFlow()

    private val _roomSession = MutableStateFlow(ActiveRoomSession())
    val roomSession: StateFlow<ActiveRoomSession> = _roomSession.asStateFlow()

    private val _myCloudRooms = MutableStateFlow<List<CloudRoomSummary>>(emptyList())
    val myCloudRooms: StateFlow<List<CloudRoomSummary>> = _myCloudRooms.asStateFlow()

    val discoveredWifiRooms: StateFlow<List<DiscoveredLocalRoom>> = nsdHelper.discoveredRooms

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _statusMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val statusMessage: SharedFlow<String> = _statusMessage.asSharedFlow()

    private val _incomingSnapshots = MutableSharedFlow<RoomSnapshot>(extraBufferCapacity = 16)
    val incomingSnapshots: SharedFlow<RoomSnapshot> = _incomingSnapshots.asSharedFlow()

    private val _localIpAddress = MutableStateFlow<String?>(LocalNetworkUtils.getLocalIpv4Address())
    val localIpAddress: StateFlow<String?> = _localIpAddress.asStateFlow()

    private var cloudRoomJob: Job? = null
    private var cloudMembersJob: Job? = null
    private var myRoomsJob: Job? = null
    private var wifiServer: LocalWifiRoomServer? = null
    private var wifiClient: LocalWifiRoomClient? = null
    private var localVersion: Long = 1L

    private val authListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        val user = firebaseAuth.currentUser
        _currentUser.value = user
        if (user != null) {
            startObservingMyRooms(user.uid)
        } else {
            cancelCloudJobs()
            _myCloudRooms.value = emptyList()
            if (_roomSession.value.transport == RoomTransport.CLOUD) {
                _roomSession.value = ActiveRoomSession()
            }
        }
    }

    init {
        auth?.addAuthStateListener(authListener)
        auth?.currentUser?.uid?.let { startObservingMyRooms(it) }
    }

    fun refreshLocalIp() {
        _localIpAddress.value = LocalNetworkUtils.getLocalIpv4Address()
    }

    fun startWifiDiscovery() {
        refreshLocalIp()
        nsdHelper.startDiscovery()
    }

    fun stopWifiDiscovery() {
        nsdHelper.stopDiscovery()
    }

    // =========================================================================
    // CLOUD ROOMS (Firebase Firestore)
    // =========================================================================

    fun createCloudRoom(initialSnapshot: RoomSnapshot) {
        if (!cloudRepository.isAvailable || auth == null) {
            _statusMessage.tryEmit("Cloud Rooms require Firebase config in this build. Use Local Wi-Fi Rooms instead.")
            return
        }
        val user = auth.currentUser
        if (user == null) {
            _statusMessage.tryEmit("Sign in with Google first to create an online room.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            leaveActiveRoomInternal(silent = true)
            cloudRepository.createRoom(initialSnapshot)
                .onSuccess { code ->
                    localVersion = 1L
                    _roomSession.value = ActiveRoomSession(
                        transport = RoomTransport.CLOUD,
                        roomCode = code,
                        hostName = user.displayName?.takeIf { it.isNotBlank() } ?: "Host",
                        role = RoomRole.HOST,
                        openScoring = false,
                        active = true,
                        version = 1L,
                        controllerUids = listOf(user.uid),
                        memberUids = listOf(user.uid)
                    )
                    attachCloudListeners(code, user.uid, isHost = true)
                    _statusMessage.tryEmit("Cloud Room $code created! Share the code.")
                }
                .onFailure { err ->
                    _statusMessage.tryEmit(err.localizedMessage ?: "Failed to create room.")
                }
            _isBusy.value = false
        }
    }

    fun joinCloudRoom(rawCode: String) {
        if (!cloudRepository.isAvailable || auth == null) {
            _statusMessage.tryEmit("Cloud Rooms require Firebase config in this build. Use Local Wi-Fi Rooms instead.")
            return
        }
        val user = auth.currentUser
        if (user == null) {
            _statusMessage.tryEmit("Sign in with Google first to join an online room.")
            return
        }
        val code = RoomCodeGenerator.normalize(rawCode)
        if (code.length < 4) {
            _statusMessage.tryEmit("Enter a valid room code.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            leaveActiveRoomInternal(silent = true)
            cloudRepository.joinRoom(code)
                .onSuccess { room ->
                    localVersion = room.version
                    val role = when {
                        room.hostUid == user.uid -> RoomRole.HOST
                        user.uid in room.controllerUids -> RoomRole.SCORER
                        else -> RoomRole.VIEWER
                    }
                    _roomSession.value = ActiveRoomSession(
                        transport = RoomTransport.CLOUD,
                        roomCode = room.roomCode,
                        hostName = room.hostName,
                        role = role,
                        openScoring = room.openScoring,
                        active = room.active,
                        lastUpdatedByName = room.updatedByName,
                        version = room.version,
                        controllerUids = room.controllerUids,
                        memberUids = room.memberUids
                    )
                    _incomingSnapshots.tryEmit(room.snapshot)
                    attachCloudListeners(room.roomCode, room.hostUid, isHost = role == RoomRole.HOST)
                    _statusMessage.tryEmit("Joined Cloud Room ${room.roomCode} as ${role.name.lowercase().replaceFirstChar { it.uppercase() }}.")
                }
                .onFailure { err ->
                    _statusMessage.tryEmit(err.localizedMessage ?: "Could not join room $code.")
                }
            _isBusy.value = false
        }
    }

    private fun attachCloudListeners(roomCode: String, hostUid: String, isHost: Boolean) {
        cloudRoomJob?.cancel()
        cloudMembersJob?.cancel()

        cloudRoomJob = viewModelScope.launch {
            try {
                cloudRepository.observeRoom(roomCode).collect { room ->
                    val uid = auth?.currentUser?.uid ?: return@collect
                    if (room == null) {
                        _statusMessage.tryEmit("Room $roomCode was closed.")
                        leaveActiveRoomInternal(silent = true)
                        return@collect
                    }
                    val role = when {
                        room.hostUid == uid -> RoomRole.HOST
                        uid in room.controllerUids -> RoomRole.SCORER
                        else -> RoomRole.VIEWER
                    }
                    _roomSession.update { prev ->
                        prev.copy(
                            transport = RoomTransport.CLOUD,
                            roomCode = room.roomCode,
                            hostName = room.hostName,
                            role = role,
                            openScoring = room.openScoring,
                            active = room.active,
                            lastUpdatedByName = room.updatedByName,
                            version = room.version,
                            controllerUids = room.controllerUids,
                            memberUids = room.memberUids
                        )
                    }
                    if (!room.active && role != RoomRole.HOST) {
                        _statusMessage.tryEmit("Host ended Room $roomCode.")
                    }
                    // Apply incoming match snapshot if newer or from another user
                    if (room.version > localVersion || room.updatedByUid != uid) {
                        if (room.version >= localVersion) {
                            localVersion = room.version
                            _incomingSnapshots.tryEmit(room.snapshot)
                        }
                    }
                }
            } catch (e: CancellationException) {
                val fsErr = generateSequence(e as Throwable) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr != null) {
                    Log.w(ROOM_VM_TAG, "Cloud room stream error", fsErr)
                    _statusMessage.tryEmit(fsErr.localizedMessage ?: "Room sync error.")
                } else {
                    throw e
                }
            } catch (e: Exception) {
                Log.w(ROOM_VM_TAG, "Cloud room observation error", e)
            }
        }

        if (isHost) {
            cloudMembersJob = viewModelScope.launch {
                try {
                    cloudRepository.observeMembersForHost(roomCode, hostUid).collect { members ->
                        _roomSession.update { it.copy(members = members) }
                    }
                } catch (e: CancellationException) {
                    val fsErr = generateSequence(e as Throwable) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr != null) {
                        Log.w(ROOM_VM_TAG, "Members listener error", fsErr)
                    } else {
                        throw e
                    }
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun startObservingMyRooms(uid: String) {
        myRoomsJob?.cancel()
        myRoomsJob = viewModelScope.launch {
            try {
                cloudRepository.observeMyRooms(uid).collect { rooms ->
                    _myCloudRooms.value = rooms
                }
            } catch (e: CancellationException) {
                val fsErr = generateSequence(e as Throwable) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null) throw e
            } catch (_: Exception) {
            }
        }
    }

    // =========================================================================
    // LOCAL WI-FI / HOTSPOT ROOMS (No Cloud / No Login Needed)
    // =========================================================================

    fun hostLocalWifiRoom(hostName: String, initialSnapshot: RoomSnapshot) {
        viewModelScope.launch {
            _isBusy.value = true
            leaveActiveRoomInternal(silent = true)
            refreshLocalIp()
            val safeHost = hostName.trim().ifBlank { "Host" }.take(24)
            val code = RoomCodeGenerator.generate(6)

            val server = LocalWifiRoomServer(
                roomCode = code,
                hostName = safeHost,
                initialSnapshot = initialSnapshot,
                onRemoteSnapshotUpdate = { ev ->
                    localVersion = ev.version
                    _roomSession.update {
                        it.copy(
                            lastUpdatedByName = ev.updatedByName,
                            version = ev.version
                        )
                    }
                    _incomingSnapshots.tryEmit(ev.snapshot)
                },
                onMembersChanged = { members ->
                    _roomSession.update { it.copy(members = members) }
                },
                fontBytesProvider = fontBytesProvider
            )
            server.start(viewModelScope)
                .onSuccess { port ->
                    wifiServer = server
                    localVersion = 1L
                    val ip = LocalNetworkUtils.getLocalIpv4Address() ?: "127.0.0.1"
                    val url = "http://$ip:$port"
                    nsdHelper.advertiseRoom(code, initialSnapshot.matchTitle, safeHost, port)
                    _roomSession.value = ActiveRoomSession(
                        transport = RoomTransport.LOCAL_WIFI,
                        roomCode = code,
                        hostName = safeHost,
                        role = RoomRole.HOST,
                        openScoring = false,
                        active = true,
                        localServerUrl = url,
                        lastUpdatedByName = safeHost,
                        version = 1L,
                        members = server.getMembersSnapshot()
                    )
                    _statusMessage.tryEmit("Wi-Fi Room ready at $ip:$port")
                }
                .onFailure { err ->
                    _statusMessage.tryEmit(err.localizedMessage ?: "Failed to host Wi-Fi room.")
                }
            _isBusy.value = false
        }
    }

    fun joinLocalWifiRoom(addressInput: String, playerName: String) {
        val parsed = LocalWifiRoomClient.parseAddress(addressInput)
        if (parsed == null) {
            _statusMessage.tryEmit("Enter host IP (example: 192.168.43.1)")
            return
        }
        joinLocalWifiRoomByHostPort(parsed.first, parsed.second, playerName)
    }

    fun joinDiscoveredWifiRoom(room: DiscoveredLocalRoom, playerName: String) {
        joinLocalWifiRoomByHostPort(room.hostAddress, room.port, playerName)
    }

    private fun joinLocalWifiRoomByHostPort(host: String, port: Int, playerName: String) {
        viewModelScope.launch {
            _isBusy.value = true
            leaveActiveRoomInternal(silent = true)
            val safeName = playerName.trim().ifBlank { "Player" }.take(24)
            val client = LocalWifiRoomClient(host, port, safeName)
            client.fetchState()
                .onSuccess { initial ->
                    wifiClient = client
                    localVersion = initial.version
                    val role = if (initial.yourCanScore) RoomRole.SCORER else RoomRole.VIEWER
                    _roomSession.value = ActiveRoomSession(
                        transport = RoomTransport.LOCAL_WIFI,
                        roomCode = initial.roomCode,
                        hostName = initial.hostName,
                        role = role,
                        openScoring = initial.openScoring,
                        active = true,
                        localServerUrl = client.baseUrl,
                        lastUpdatedByName = initial.lastUpdatedByName,
                        version = initial.version,
                        members = initial.members
                    )
                    _incomingSnapshots.tryEmit(initial.snapshot)
                    client.startPolling(
                        scope = viewModelScope,
                        onState = { state ->
                            val newRole = if (state.yourCanScore) RoomRole.SCORER else RoomRole.VIEWER
                            _roomSession.update {
                                it.copy(
                                    roomCode = state.roomCode,
                                    hostName = state.hostName,
                                    role = newRole,
                                    openScoring = state.openScoring,
                                    lastUpdatedByName = state.lastUpdatedByName,
                                    version = state.version,
                                    members = state.members
                                )
                            }
                            if (state.version > localVersion) {
                                localVersion = state.version
                                _incomingSnapshots.tryEmit(state.snapshot)
                            }
                        },
                        onError = { msg ->
                            _statusMessage.tryEmit(msg)
                        }
                    )
                    _statusMessage.tryEmit("Connected to Wi-Fi Room ${initial.roomCode}!")
                }
                .onFailure {
                    _statusMessage.tryEmit("Couldn't connect to $host:$port. Check both phones share Wi-Fi/hotspot.")
                }
            _isBusy.value = false
        }
    }

    // =========================================================================
    // UNIFIED SYNC & HOST PERMISSIONS
    // =========================================================================

    fun pushLocalChange(snapshot: RoomSnapshot) {
        val session = _roomSession.value
        if (!session.isConnected || !session.canControl) return

        when (session.transport) {
            RoomTransport.CLOUD -> {
                val nextVer = ++localVersion
                viewModelScope.launch {
                    cloudRepository.pushMatchState(session.roomCode, snapshot, nextVer)
                        .onFailure { err ->
                            _statusMessage.tryEmit(err.localizedMessage ?: "Cloud sync failed.")
                        }
                }
            }
            RoomTransport.LOCAL_WIFI -> {
                val server = wifiServer
                val client = wifiClient
                if (server != null) {
                    server.updateSnapshot(snapshot, session.hostName)
                    localVersion = server.currentVersion()
                    _roomSession.update {
                        it.copy(version = localVersion, lastUpdatedByName = session.hostName)
                    }
                } else if (client != null) {
                    viewModelScope.launch {
                        client.pushUpdate(snapshot)
                            .onSuccess { updated ->
                                localVersion = updated.version
                            }
                            .onFailure { err ->
                                _statusMessage.tryEmit(err.localizedMessage ?: "Wi-Fi sync failed.")
                            }
                    }
                }
            }
            RoomTransport.NONE -> Unit
        }
    }

    fun toggleOpenScoring() {
        val session = _roomSession.value
        if (!session.isConnected || session.role != RoomRole.HOST) return
        val newValue = !session.openScoring
        when (session.transport) {
            RoomTransport.CLOUD -> {
                val nextVer = ++localVersion
                viewModelScope.launch {
                    cloudRepository.setOpenScoring(session.roomCode, newValue, nextVer)
                        .onFailure { _statusMessage.tryEmit("Could not update scoring mode.") }
                }
            }
            RoomTransport.LOCAL_WIFI -> {
                wifiServer?.setOpenScoring(newValue)
                _roomSession.update { it.copy(openScoring = newValue) }
            }
            RoomTransport.NONE -> Unit
        }
    }

    fun setMemberCanScore(member: RoomMemberInfo, canScore: Boolean) {
        val session = _roomSession.value
        if (!session.isConnected || session.role != RoomRole.HOST || member.isHost) return
        when (session.transport) {
            RoomTransport.CLOUD -> {
                val nextVer = ++localVersion
                viewModelScope.launch {
                    cloudRepository.setMemberCanScore(session.roomCode, member.id, canScore, nextVer)
                        .onFailure { _statusMessage.tryEmit("Could not update permission.") }
                }
            }
            RoomTransport.LOCAL_WIFI -> {
                wifiServer?.setClientCanScore(member.id, canScore)
            }
            RoomTransport.NONE -> Unit
        }
    }

    fun leaveOrEndRoom() {
        viewModelScope.launch {
            leaveActiveRoomInternal(silent = false)
        }
    }

    suspend fun prepareForSignOut() {
        cancelCloudJobs()
        val session = _roomSession.value
        if (session.transport == RoomTransport.CLOUD && session.isConnected) {
            cloudRepository.leaveRoom(session.roomCode, session.role == RoomRole.HOST)
            _roomSession.value = ActiveRoomSession()
        }
    }

    private suspend fun leaveActiveRoomInternal(silent: Boolean) {
        val session = _roomSession.value
        cancelCloudJobs()
        when (session.transport) {
            RoomTransport.CLOUD -> {
                if (session.isConnected) {
                    cloudRepository.leaveRoom(session.roomCode, session.role == RoomRole.HOST)
                }
            }
            RoomTransport.LOCAL_WIFI -> {
                nsdHelper.stopAdvertising()
                wifiServer?.stop()
                wifiServer = null
                wifiClient?.leave()
                wifiClient = null
            }
            RoomTransport.NONE -> Unit
        }
        _roomSession.value = ActiveRoomSession()
        if (!silent && session.isConnected) {
            _statusMessage.tryEmit(
                if (session.role == RoomRole.HOST) "Room ${session.roomCode} closed."
                else "Left Room ${session.roomCode}."
            )
        }
    }

    private fun cancelCloudJobs() {
        cloudRoomJob?.cancel()
        cloudRoomJob = null
        cloudMembersJob?.cancel()
        cloudMembersJob = null
    }

    override fun onCleared() {
        super.onCleared()
        auth?.removeAuthStateListener(authListener)
        cancelCloudJobs()
        myRoomsJob?.cancel()
        nsdHelper.stopAdvertising()
        nsdHelper.stopDiscovery()
        wifiServer?.stop()
        wifiClient?.stopPolling()
    }
}

class RoomViewModelFactory(
    private val cloudRepository: CloudRoomRepository,
    private val nsdHelper: LocalWifiNsdHelper,
    private val fontBytesProvider: ((String) -> ByteArray?)? = null
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(RoomViewModel::class.java)) {
            return RoomViewModel(cloudRepository, nsdHelper, fontBytesProvider = fontBytesProvider) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
