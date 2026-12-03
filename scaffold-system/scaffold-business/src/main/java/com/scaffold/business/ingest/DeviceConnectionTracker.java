package com.scaffold.business.ingest;

import com.scaffold.business.device.mapper.DeviceMapper;
import com.scaffold.business.network.mapper.NetworkMapper;
import com.scaffold.business.scene.engine.SceneRuleEngine;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class DeviceConnectionTracker {
    private final DeviceMapper devices;
    private final DeviceStatusWebSocket statusWebSocket;
    private final NetworkMapper networks;
    private final SceneRuleEngine sceneEngine;
    private final Map<String, Long> networkByConnection = new HashMap<>();
    private final Map<String, Long> recordByConnection = new HashMap<>();
    private final Map<Long, Set<String>> connectionsByNetwork = new HashMap<>();

    public DeviceConnectionTracker(DeviceMapper devices, DeviceStatusWebSocket statusWebSocket,
            NetworkMapper networks, SceneRuleEngine sceneEngine) {
        this.devices = devices;
        this.statusWebSocket = statusWebSocket;
        this.networks = networks;
        this.sceneEngine = sceneEngine;
    }

    public synchronized void resetStaleConnections() {
        networks.closeStaleTcpConnections();
        devices.resetConnectedCommunicationStatuses();
        networks.resetConnectionStatuses();
        networkByConnection.clear();
        recordByConnection.clear();
        connectionsByNetwork.clear();
    }

    public synchronized void connected(String connectionId, long networkId, Long recordId) {
        if (networkByConnection.containsKey(connectionId)) return;
        Set<String> connections = connectionsByNetwork.computeIfAbsent(networkId, ignored -> new HashSet<>());
        if (connections.isEmpty()) {
            networks.updateConnectionStatus(networkId, 1);
            devices.updateNetworkCommunicationStatus(networkId, 1);
            statusWebSocket.broadcast(networkId, 1);
        }
        connections.add(connectionId);
        networkByConnection.put(connectionId, networkId);
        if (recordId != null) recordByConnection.put(connectionId, recordId);
    }

    public synchronized void disconnected(String connectionId) {
        Long networkId = networkByConnection.remove(connectionId);
        Long recordId = recordByConnection.remove(connectionId);
        if (recordId != null) networks.closeConnection(recordId);
        if (networkId == null) return;
        Set<String> connections = connectionsByNetwork.get(networkId);
        connections.remove(connectionId);
        if (connections.isEmpty()) {
            connectionsByNetwork.remove(networkId);
            List<Long> onlineDevices = devices.selectOnlineDeviceIdsByNetwork(networkId);
            networks.updateConnectionStatus(networkId, 0);
            devices.updateNetworkCommunicationStatus(networkId, 2);
            statusWebSocket.broadcast(networkId, 2);
            sceneEngine.onDevicesOffline(onlineDevices);
        }
    }

    public synchronized void deviceReported(Long deviceId) {
        if (deviceId != null && devices.markCommunicationConnected(deviceId) > 0) {
            sceneEngine.onDeviceOnline(deviceId);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public synchronized void refreshDevice(DeviceMetadataChanged change) {
        for (String code : change.codes()) {
            Long networkId = devices.selectNetworkIdByCode(code);
            if (networkId != null) {
                var connections = connectionsByNetwork.get(networkId);
                devices.updateCommunicationStatusByCode(code, connections != null && !connections.isEmpty() ? 1 : 2);
            }
        }
    }
}
