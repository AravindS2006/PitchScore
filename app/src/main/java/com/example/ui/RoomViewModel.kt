package com.example.ui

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
import com.example.room.LocalNetworkUtils
import com.example.room.LocalWifiNsdHelper
import com.example.room.LocalWifiRoomClient
import com.example.room.LocalWifiRoomServer
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class RoomViewModel(
    private val nsdHelper: LocalWifiNsdHelper,
    private val fontBytesProvider: ((String) -> ByteArray?)? = null
) : ViewModel() {

    private val _roomSession = MutableStateFlow(ActiveRoomSession())
    val roomSession: StateFlow<ActiveRoomSession> = _roomSession.asStateFlow()

    val discoveredWifiRooms: StateFlow<List<DiscoveredLocalRoom>> = nsdHelper.discoveredRooms

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _statusMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val statusMessage: SharedFlow<String> = _statusMessage.asSharedFlow()

    private val _incomingSnapshots = MutableSharedFlow<RoomSnapshot>(extraBufferCapacity = 16)
    val incomingSnapshots: SharedFlow<RoomSnapshot> = _incomingSnapshots.asSharedFlow()

    private val _localIpAddress = MutableStateFlow<String?>(LocalNetworkUtils.getLocalIpv4Address())
    val localIpAddress: StateFlow<String?> = _localIpAddress.asStateFlow()

    private var wifiServer: LocalWifiRoomServer? = null
    private var wifiClient: LocalWifiRoomClient? = null
    private var localVersion: Long = 1L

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
                    val lanIp = LocalNetworkUtils.getLocalIpv4Address()
                    val url = if (lanIp != null) "http://$lanIp:$port" else "http://127.0.0.1:$port"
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
                    if (lanIp != null) {
                        _statusMessage.tryEmit("Wi-Fi Room ready at $lanIp:$port")
                    } else {
                        _statusMessage.tryEmit("Server started! Connect to Wi-Fi or turn on Hotspot so others can join.")
                    }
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

    fun pushLocalChange(snapshot: RoomSnapshot) {
        val session = _roomSession.value
        if (!session.isConnected || !session.canControl) return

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

    fun toggleOpenScoring() {
        val session = _roomSession.value
        if (!session.isConnected || session.role != RoomRole.HOST) return
        val newValue = !session.openScoring
        wifiServer?.setOpenScoring(newValue)
        _roomSession.update { it.copy(openScoring = newValue) }
    }

    fun setMemberCanScore(member: RoomMemberInfo, canScore: Boolean) {
        val session = _roomSession.value
        if (!session.isConnected || session.role != RoomRole.HOST || member.isHost) return
        wifiServer?.setClientCanScore(member.id, canScore)
    }

    fun leaveOrEndRoom() {
        viewModelScope.launch {
            leaveActiveRoomInternal(silent = false)
        }
    }

    private suspend fun leaveActiveRoomInternal(silent: Boolean) {
        val session = _roomSession.value
        if (session.transport == RoomTransport.LOCAL_WIFI) {
            nsdHelper.stopAdvertising()
            wifiServer?.stop()
            wifiServer = null
            wifiClient?.leave()
            wifiClient = null
        }
        _roomSession.value = ActiveRoomSession()
        if (!silent && session.isConnected) {
            _statusMessage.tryEmit(
                if (session.role == RoomRole.HOST) "Room ${session.roomCode} closed."
                else "Left Room ${session.roomCode}."
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        nsdHelper.stopAdvertising()
        nsdHelper.stopDiscovery()
        wifiServer?.stop()
        wifiClient?.stopPolling()
    }
}

class RoomViewModelFactory(
    private val nsdHelper: LocalWifiNsdHelper,
    private val fontBytesProvider: ((String) -> ByteArray?)? = null
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(RoomViewModel::class.java)) {
            return RoomViewModel(nsdHelper, fontBytesProvider = fontBytesProvider) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
