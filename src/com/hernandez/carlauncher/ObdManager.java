package com.hernandez.carlauncher;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Motor OBD-II para adaptadores VLinker/ELM327.
 *
 * Intenta Bluetooth clásico (SPP) y BLE (FFE0/FFE1, Nordic UART o el primer
 * servicio con escritura + notificación). Mantiene un hilo propio y publica
 * instantáneas de {@link ObdState}.
 */
public final class ObdManager {

    private static final String TAG = "HernandezObd";
    private static final UUID SPP_UUID =
            UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    private static final UUID CCCD_UUID =
            UUID.fromString("00002902-0000-1000-8000-00805F9B34FB");
    private static final UUID FFE0 = UUID.fromString("0000FFE0-0000-1000-8000-00805F9B34FB");
    private static final UUID FFE1 = UUID.fromString("0000FFE1-0000-1000-8000-00805F9B34FB");
    private static final UUID NUS_SERVICE =
            UUID.fromString("6E400001-B5A3-F393-E0A9-E50E24DCCA9E");
    private static final UUID NUS_RX =
            UUID.fromString("6E400002-B5A3-F393-E0A9-E50E24DCCA9E");
    private static final UUID NUS_TX =
            UUID.fromString("6E400003-B5A3-F393-E0A9-E50E24DCCA9E");

    private static final String CMD_DTC_READ = "__DTC_READ__";
    private static final String CMD_DTC_CLEAR = "__DTC_CLEAR__";

    public interface Callback {
        void onState(ObdState state);
    }

    private interface Transport {
        void connect() throws Exception;
        void write(String data) throws Exception;
        String readUntil(char terminator, long timeoutMs) throws Exception;
        void drain();
        String describe();
        void close();
    }

    private final Context context;
    private final Callback callback;
    private final ObdState state = new ObdState();
    private final LinkedBlockingQueue<String> userCommands = new LinkedBlockingQueue<>();
    private final Object lifecycle = new Object();

    private volatile boolean running;
    private Thread worker;
    private Transport transport;
    private String address = "";
    private String name = "";
    private int mode = Prefs.OBD_MODE_AUTO;

    public ObdManager(Context context, Callback callback) {
        this.context = context.getApplicationContext();
        this.callback = callback;
    }

    public void connect(String address, String name, int mode) {
        synchronized (lifecycle) {
            stopInternal();
            this.address = address == null ? "" : address;
            this.name = name == null ? "" : name;
            this.mode = mode;
            state.connected = false;
            state.connecting = true;
            state.status = "Conectando…";
            state.deviceName = this.name;
            state.error = "";
            state.updatedAt = 0;
            publish();
            running = true;
            worker = new Thread(new Runnable() {
                @Override public void run() {
                    runLoop();
                }
            }, "obd-elm327");
            worker.setDaemon(true);
            worker.start();
        }
    }

    public void disconnect() {
        synchronized (lifecycle) {
            running = false;
            closeTransport();
            if (worker != null) {
                worker.interrupt();
                worker = null;
            }
        }
        state.connected = false;
        state.connecting = false;
        state.status = "Desconectado";
        publish();
    }

    public void shutdown() {
        disconnect();
    }

    public boolean isRunning() {
        return running;
    }

    public String deviceName() {
        return name;
    }

    public void readDtcs() {
        if (running) userCommands.offer(CMD_DTC_READ);
    }

    public void clearDtcs() {
        if (running) userCommands.offer(CMD_DTC_CLEAR);
    }

    private void stopInternal() {
        running = false;
        closeTransport();
        if (worker != null) {
            worker.interrupt();
            try {
                worker.join(800);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            worker = null;
        }
    }

    private void runLoop() {
        int attempt = 0;
        while (running) {
            try {
                openTransport();
                state.connected = true;
                state.connecting = false;
                state.error = "";
                state.status = "Inicializando ELM327…";
                state.deviceName = name.length() > 0 ? name : transport.describe();
                publish();
                sleep(350);
                initElm();
                state.status = "Leyendo datos";
                state.updatedAt = System.currentTimeMillis();
                publish();
                pollLoop();
            } catch (Throwable t) {
                if (!running) break;
                Log.w(TAG, "conexión OBD: " + t.getMessage(), t);
                state.connected = false;
                state.connecting = attempt == 0;
                state.error = friendly(t);
                state.status = "Reconectando…";
                state.rpm = -1;
                state.speed = -1;
                publish();
                closeTransport();
                sleep(3000);
                attempt++;
            } finally {
                closeTransport();
            }
        }
        if (!state.connected) {
            state.connecting = false;
            state.status = "Desconectado";
            publish();
        }
    }

    private void openTransport() throws Exception {
        BluetoothManager bm = (BluetoothManager)
                context.getSystemService(Context.BLUETOOTH_SERVICE);
        if (bm == null) throw new IOException("Bluetooth no disponible");
        BluetoothAdapter adapter = bm.getAdapter();
        if (adapter == null) throw new IOException("Bluetooth no disponible");
        if (!hasPermission(Manifest.permission.BLUETOOTH_CONNECT)) {
            throw new SecurityException("Permiso Bluetooth denegado");
        }
        if (!adapter.isEnabled()) throw new IOException("Activa Bluetooth");
        try {
            adapter.cancelDiscovery();
        } catch (Throwable ignored) {
        }
        if (address.length() == 0) throw new IOException("Elige un dispositivo OBD");

        if (mode == Prefs.OBD_MODE_BLE) {
            BleTransport ble = new BleTransport(adapter, address);
            transport = ble;
            ble.connect();
            return;
        }
        if (mode == Prefs.OBD_MODE_CLASSIC) {
            ClassicTransport classic = new ClassicTransport(adapter, address);
            transport = classic;
            classic.connect();
            return;
        }
        // Auto: clásico primero, BLE después (VLinker MC+ es dual).
        ClassicTransport classic = new ClassicTransport(adapter, address);
        transport = classic;
        try {
            classic.connect();
        } catch (Throwable t) {
            Log.i(TAG, "SPP no disponible, probando BLE: " + t.getMessage());
            classic.close();
            BleTransport ble = new BleTransport(adapter, address);
            transport = ble;
            ble.connect();
        }
    }

    private void initElm() throws Exception {
        exchange(Elm327.CMD_RESET, 3500);
        sleep(300);
        exchange(Elm327.CMD_ECHO_OFF, 1200);
        exchange(Elm327.CMD_LINEFEED_OFF, 1200);
        exchange(Elm327.CMD_SPACES_ON, 1200);
        exchange(Elm327.CMD_HEADERS_OFF, 1200);
        exchange(Elm327.CMD_AUTO_PROTOCOL, 3500);
        String protocol = exchange(Elm327.CMD_PROTOCOL, 1500);
        state.protocol = Elm327.describeProtocol(protocol);
        state.status = "Leyendo datos";
        publish();
    }

    private void pollLoop() throws Exception {
        long lastSlow = 0;
        while (running) {
            String pending = userCommands.poll();
            if (pending != null) {
                handleUserCommand(pending);
            }
            pollPid(Elm327.PID_RPM, 2);
            pollPid(Elm327.PID_SPEED, 1);
            pollPid(Elm327.PID_COOLANT, 1);
            boolean gotVoltage = pollPid(Elm327.PID_VOLTAGE, 2);
            long now = System.currentTimeMillis();
            if (!gotVoltage && now - lastSlow > 1800) {
                pollAdapterVoltage();
            }
            if (now - lastSlow > 2200) {
                pollPid(Elm327.PID_THROTTLE, 1);
                pollPid(Elm327.PID_INTAKE, 1);
                pollPid(Elm327.PID_FUEL_LEVEL, 1);
                lastSlow = now;
            }
            state.connected = true;
            state.updatedAt = now;
            publish();
            sleep(110);
        }
    }

    private boolean pollPid(int pid, int minBytes) throws Exception {
        String raw = exchange(Elm327.pidCommand(pid), 1400);
        int[] data = Elm327.parsePid(raw, pid);
        if (data == null || data.length < minBytes) return false;
        switch (pid) {
            case Elm327.PID_RPM:
                state.rpm = Elm327.rpm(data);
                break;
            case Elm327.PID_SPEED:
                state.speed = Elm327.speed(data);
                break;
            case Elm327.PID_COOLANT:
                state.coolant = Elm327.coolant(data);
                break;
            case Elm327.PID_VOLTAGE:
                double v = Elm327.voltage(data);
                if (v > 5 && v < 20) state.voltage = v;
                break;
            case Elm327.PID_THROTTLE:
                state.throttle = Elm327.percent(data);
                break;
            case Elm327.PID_INTAKE:
                state.intake = Elm327.temperature(data);
                break;
            case Elm327.PID_FUEL_LEVEL:
                state.fuel = Elm327.percent(data);
                break;
            case Elm327.PID_MAF:
                state.maf = Elm327.maf(data);
                break;
            case Elm327.PID_OIL:
                state.oil = Elm327.temperature(data);
                break;
            default:
                break;
        }
        return true;
    }

    private void pollAdapterVoltage() throws Exception {
        String raw = exchange("ATRV", 1000);
        double v = parseVoltageText(raw);
        if (v > 5 && v < 20) state.voltage = v;
    }

    static double parseVoltageText(String raw) {
        if (raw == null) return -1;
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("([0-9]{1,2}[.,][0-9])\\s*V", java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(raw);
        if (!m.find()) return -1;
        try {
            return Double.parseDouble(m.group(1).replace(',', '.'));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private void handleUserCommand(String command) throws Exception {
        if (CMD_DTC_READ.equals(command)) {
            String raw = exchange("03", 4500);
            List<String> codes = Elm327.parseDtcs(raw);
            state.dtcs = codes;
            state.dtcCount = codes.size();
            state.status = codes.isEmpty() ? "Sin códigos DTC" : "Códigos DTC leídos";
            publish();
        } else if (CMD_DTC_CLEAR.equals(command)) {
            exchange("04", 4500);
            state.dtcs.clear();
            state.dtcCount = 0;
            state.status = "Códigos DTC borrados";
            publish();
        }
    }

    private String exchange(String command, long timeoutMs) throws Exception {
        Transport t = transport;
        if (t == null) throw new IOException("Sin conexión");
        t.drain();
        t.write(command + "\r");
        return t.readUntil('>', timeoutMs);
    }

    private void publish() {
        if (callback == null) return;
        try {
            callback.onState(state.copy());
        } catch (Throwable ignored) {
        }
    }

    private void closeTransport() {
        Transport t = transport;
        transport = null;
        if (t != null) {
            try {
                t.close();
            } catch (Throwable ignored) {
            }
        }
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private boolean hasPermission(String permission) {
        if (Build.VERSION.SDK_INT < 31 && permission.equals(Manifest.permission.BLUETOOTH_CONNECT)) {
            return true;
        }
        return context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    private static String friendly(Throwable t) {
        if (t == null) return "Error desconocido";
        String m = t.getMessage();
        if (t instanceof SecurityException) return "Permiso Bluetooth denegado";
        if (m == null || m.length() == 0) return "No se pudo conectar";
        String lower = m.toLowerCase(Locale.ROOT);
        if (lower.contains("read failed") || lower.contains("socket")
                || lower.contains("broken pipe") || lower.contains("connection")) {
            return "Sin respuesta del VLinker";
        }
        return m;
    }

    // ------------------------------------------------------------ clásico

    private final class ClassicTransport implements Transport {
        private final BluetoothAdapter adapter;
        private final String deviceAddress;
        private BluetoothSocket socket;
        private InputStream in;
        private OutputStream out;

        ClassicTransport(BluetoothAdapter adapter, String deviceAddress) {
            this.adapter = adapter;
            this.deviceAddress = deviceAddress;
        }

        @Override public void connect() throws Exception {
            BluetoothDevice device = adapter.getRemoteDevice(deviceAddress);
            socket = device.createRfcommSocketToServiceRecord(SPP_UUID);
            socket.connect();
            in = socket.getInputStream();
            out = socket.getOutputStream();
        }

        @Override public void write(String data) throws Exception {
            if (out == null) throw new IOException("Sin salida");
            out.write(data.getBytes("US-ASCII"));
            out.flush();
        }

        @Override public String readUntil(char terminator, long timeoutMs) throws Exception {
            if (in == null) throw new IOException("Sin entrada");
            StringBuilder sb = new StringBuilder();
            long deadline = SystemClock.elapsedRealtime() + timeoutMs;
            long lastData = 0;
            byte[] buffer = new byte[256];
            while (running && SystemClock.elapsedRealtime() < deadline) {
                int available = in.available();
                if (available > 0) {
                    int n = in.read(buffer, 0, Math.min(buffer.length, available));
                    if (n > 0) {
                        sb.append(new String(buffer, 0, n, "US-ASCII"));
                        lastData = SystemClock.elapsedRealtime();
                        if (sb.indexOf(String.valueOf(terminator)) >= 0) break;
                    }
                } else {
                    if (sb.length() > 0 && SystemClock.elapsedRealtime() - lastData > 260) break;
                    Thread.sleep(10);
                }
            }
            return sb.toString();
        }

        @Override public void drain() {
            try {
                while (in != null && in.available() > 0) {
                    in.read();
                }
            } catch (Throwable ignored) {
            }
        }

        @Override public String describe() {
            try {
                BluetoothDevice device = adapter.getRemoteDevice(deviceAddress);
                String n = device.getName();
                if (n != null && n.length() > 0) return n;
            } catch (Throwable ignored) {
            }
            return "VLinker";
        }

        @Override public void close() {
            try {
                if (socket != null) socket.close();
            } catch (Throwable ignored) {
            }
            socket = null;
            in = null;
            out = null;
        }
    }

    // ------------------------------------------------------------ BLE

    private final class BleTransport implements Transport {
        private final BluetoothAdapter adapter;
        private final String deviceAddress;
        private final LinkedBlockingQueue<byte[]> incoming = new LinkedBlockingQueue<>();
        private BluetoothGatt gatt;
        private BluetoothGattCharacteristic writeChar;
        private BluetoothGattCharacteristic notifyChar;
        private volatile boolean ready;
        private volatile String error;
        private CountDownLatch readyLatch;
        private CountDownLatch writeLatch;

        BleTransport(BluetoothAdapter adapter, String deviceAddress) {
            this.adapter = adapter;
            this.deviceAddress = deviceAddress;
        }

        @Override public void connect() throws Exception {
            BluetoothDevice device = adapter.getRemoteDevice(deviceAddress);
            readyLatch = new CountDownLatch(1);
            gatt = device.connectGatt(context, false, new GattCallback(),
                    BluetoothDevice.TRANSPORT_LE);
            if (gatt == null) throw new IOException("No se pudo abrir GATT");
            if (!readyLatch.await(15, TimeUnit.SECONDS)) {
                close();
                throw new IOException(error != null ? error : "Tiempo de espera BLE");
            }
            if (!ready) {
                close();
                throw new IOException(error != null ? error : "Servicio BLE no compatible");
            }
        }

        @Override public void write(String data) throws Exception {
            BluetoothGattCharacteristic c = writeChar;
            if (c == null || gatt == null) throw new IOException("Sin característica BLE");
            byte[] bytes = data.getBytes("US-ASCII");
            for (int offset = 0; offset < bytes.length; offset += 20) {
                int len = Math.min(20, bytes.length - offset);
                byte[] chunk = new byte[len];
                System.arraycopy(bytes, offset, chunk, 0, len);
                writeLatch = new CountDownLatch(1);
                c.setValue(chunk);
                if (!gatt.writeCharacteristic(c)) {
                    throw new IOException("BLE ocupado");
                }
                if (!writeLatch.await(2000, TimeUnit.MILLISECONDS)) {
                    throw new IOException("Tiempo de escritura BLE");
                }
                Thread.sleep(15);
            }
        }

        @Override public String readUntil(char terminator, long timeoutMs) throws Exception {
            StringBuilder sb = new StringBuilder();
            long deadline = SystemClock.elapsedRealtime() + timeoutMs;
            long lastData = 0;
            while (running && SystemClock.elapsedRealtime() < deadline) {
                byte[] chunk = incoming.poll(50, TimeUnit.MILLISECONDS);
                if (chunk != null && chunk.length > 0) {
                    sb.append(new String(chunk, "US-ASCII"));
                    lastData = SystemClock.elapsedRealtime();
                    if (sb.indexOf(String.valueOf(terminator)) >= 0) break;
                } else if (sb.length() > 0
                        && SystemClock.elapsedRealtime() - lastData > 260) {
                    break;
                }
            }
            return sb.toString();
        }

        @Override public void drain() {
            incoming.clear();
        }

        @Override public String describe() {
            try {
                BluetoothDevice device = adapter.getRemoteDevice(deviceAddress);
                String n = device.getName();
                if (n != null && n.length() > 0) return n;
            } catch (Throwable ignored) {
            }
            return "VLinker BLE";
        }

        @Override public void close() {
            try {
                if (gatt != null) {
                    gatt.disconnect();
                    gatt.close();
                }
            } catch (Throwable ignored) {
            }
            gatt = null;
            writeChar = null;
            notifyChar = null;
            ready = false;
            incoming.clear();
            if (readyLatch != null) readyLatch.countDown();
        }

        private final class GattCallback extends BluetoothGattCallback {
            @Override public void onConnectionStateChange(BluetoothGatt g, int status, int newState) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    error = "Error BLE " + status;
                    readyLatch.countDown();
                    return;
                }
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    try {
                        g.discoverServices();
                    } catch (Throwable t) {
                        error = "No se pudieron descubrir servicios";
                        readyLatch.countDown();
                    }
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    ready = false;
                    readyLatch.countDown();
                }
            }

            @Override public void onServicesDiscovered(BluetoothGatt g, int status) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    error = "Descubrimiento BLE falló";
                    readyLatch.countDown();
                    return;
                }
                BluetoothGattCharacteristic write = null;
                BluetoothGattCharacteristic notify = null;

                BluetoothGattService ffe0 = g.getService(FFE0);
                if (ffe0 != null) {
                    BluetoothGattCharacteristic ffe1 = ffe0.getCharacteristic(FFE1);
                    if (ffe1 != null) {
                        if (has(ffe1, BluetoothGattCharacteristic.PROPERTY_WRITE)
                                || has(ffe1, BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)) {
                            write = ffe1;
                        }
                        if (has(ffe1, BluetoothGattCharacteristic.PROPERTY_NOTIFY)
                                || has(ffe1, BluetoothGattCharacteristic.PROPERTY_INDICATE)) {
                            notify = ffe1;
                        }
                    }
                }

                if (write == null || notify == null) {
                    BluetoothGattService nus = g.getService(NUS_SERVICE);
                    if (nus != null) {
                        BluetoothGattCharacteristic rx = nus.getCharacteristic(NUS_RX);
                        BluetoothGattCharacteristic tx = nus.getCharacteristic(NUS_TX);
                        if (rx != null && has(rx, BluetoothGattCharacteristic.PROPERTY_WRITE)) {
                            write = rx;
                        }
                        if (tx != null && (has(tx, BluetoothGattCharacteristic.PROPERTY_NOTIFY)
                                || has(tx, BluetoothGattCharacteristic.PROPERTY_INDICATE))) {
                            notify = tx;
                        }
                    }
                }

                if (write == null || notify == null) {
                    List<BluetoothGattService> services = g.getServices();
                    if (services != null) {
                        for (BluetoothGattService service : services) {
                            for (BluetoothGattCharacteristic c : service.getCharacteristics()) {
                                if (write == null && (has(c,
                                        BluetoothGattCharacteristic.PROPERTY_WRITE)
                                        || has(c, BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE))) {
                                    write = c;
                                }
                                if (notify == null && (has(c,
                                        BluetoothGattCharacteristic.PROPERTY_NOTIFY)
                                        || has(c, BluetoothGattCharacteristic.PROPERTY_INDICATE))) {
                                    notify = c;
                                }
                            }
                        }
                    }
                }

                if (write == null || notify == null) {
                    error = "El VLinker no expone un puerto BLE compatible";
                    readyLatch.countDown();
                    return;
                }

                writeChar = write;
                notifyChar = notify;
                try {
                    g.setCharacteristicNotification(notify, true);
                    BluetoothGattDescriptor cccd = notify.getDescriptor(CCCD_UUID);
                    if (cccd != null) {
                        cccd.setValue(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
                        g.writeDescriptor(cccd);
                    }
                    ready = true;
                } catch (Throwable t) {
                    error = "No se activó la notificación BLE";
                    ready = false;
                }
                readyLatch.countDown();
            }

            @Override public void onCharacteristicChanged(BluetoothGatt g,
                                                          BluetoothGattCharacteristic c) {
                enqueue(c == null ? null : c.getValue());
            }

            @Override public void onCharacteristicChanged(BluetoothGatt g,
                                                          BluetoothGattCharacteristic c,
                                                          byte[] value) {
                enqueue(value);
            }

            @Override public void onCharacteristicWrite(BluetoothGatt g,
                                                        BluetoothGattCharacteristic c,
                                                        int status) {
                CountDownLatch latch = writeLatch;
                if (latch != null) latch.countDown();
            }
        }

        private void enqueue(byte[] value) {
            if (value != null && value.length > 0) {
                incoming.offer(value.clone());
            }
        }

        private boolean has(BluetoothGattCharacteristic c, int property) {
            return (c.getProperties() & property) != 0;
        }
    }
}
