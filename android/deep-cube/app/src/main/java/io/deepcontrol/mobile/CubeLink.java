package io.deepcontrol.mobile;

import android.bluetooth.*;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** All GATT operations and state transitions run on the main looper. */
final class CubeLink {
    static final UUID SERVICE = UUID.fromString("98658f38-e4e3-4ac4-8e14-b1b7ff024353");
    static final UUID STATE = UUID.fromString("98658f39-e4e3-4ac4-8e14-b1b7ff024353");
    static final UUID CONTROL = UUID.fromString("98658f3a-e4e3-4ac4-8e14-b1b7ff024353");
    static final UUID INFO = standard("180a"), MODEL = standard("2a24"), FW = standard("2a26"), HW = standard("2a27");
    static final UUID SETTINGS = UUID.fromString("9b5bfb12-20d7-4730-aa0c-993ea99fd4cd");
    private static UUID standard(String id) { return UUID.fromString("0000"+id+"-0000-1000-8000-00805f9b34fb"); }

    private final Context context;
    final String address;
    private final Runnable changed;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private BluetoothGatt gatt;
    private BluetoothGattCharacteristic stateChar, commandChar;
    private UUID reading;
    private boolean writing, sent;
    private byte[] command;
    private int expectedId, expectedPower, expectedSeconds, stopId;
    private long confirmUntil;
    long localStart;
    int localId = -1, localSeconds;
    String status = "Нет связи", message = "", firmware = "", hardware = "";
    boolean hasSettings;
    String model = "";
    Protocol.State state;
    final Runnable timeout = () -> fail("Кубик не ответил. Проверьте питание и соединение с другими устройствами.");
    final Runnable poll = () -> read(stateChar);

    CubeLink(Context ctx, String address, Runnable changed) {
        context = ctx; this.address = address; this.changed = changed;
    }
    boolean open() { return gatt != null; }
    boolean busy() { return command != null; }

    void connect() {
        close();
        BluetoothManager manager = context.getSystemService(BluetoothManager.class);
        BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
        try {
            if (adapter == null || !adapter.isEnabled()) { fail("Включите Bluetooth и повторите подключение."); return; }
            status = "Подключение…"; message = "";
            gatt = adapter.getRemoteDevice(address).connectGatt(context, false, callbacks, BluetoothDevice.TRANSPORT_LE);
            if (gatt == null) { fail("Не удалось открыть Bluetooth-соединение."); return; }
            arm(16000);
        } catch (SecurityException e) { fail("Разрешите доступ к устройствам поблизости."); }
        changed.run();
    }

    void close() {
        handler.removeCallbacksAndMessages(null);
        BluetoothGatt old = gatt; gatt = null;
        if (old != null) {
            try { old.disconnect(); } catch (SecurityException ignored) {}
            try { old.close(); } catch (SecurityException ignored) {}
        }
        reading = null; writing = false; command = null; sent = false; state = null;
        stateChar = commandChar = null; localId = -1; firmware = hardware = ""; hasSettings = false;
        status = "Нет связи"; model = "";
    }
    private void fail(String reason) { close(); message = reason; changed.run(); }
    private void arm(int ms) { handler.removeCallbacks(timeout); handler.postDelayed(timeout, ms); }

    void request(int id, int power, int seconds) {
        if (gatt == null || state == null || busy()) return;
        if ((id < 0) != state.active()) return;
        command = id < 0 ? new byte[]{0x3c,0,0,0,0,0,0,0} : Protocol.start(model,id,power,seconds);
        expectedId = id; expectedPower = power; expectedSeconds = seconds; stopId = state.id;
        sent = false; message = ""; handler.removeCallbacks(poll);
        // Preflight even if a periodic read is already in flight.
        if (reading == null) read(stateChar);
        changed.run();
    }

    private void read(BluetoothGattCharacteristic c) {
        if (gatt == null || c == null || reading != null || writing) return;
        reading = c.getUuid(); arm(7000);
        try { if (!gatt.readCharacteristic(c)) fail("Не удалось прочитать данные кубика."); }
        catch (SecurityException e) { fail("Доступ к Bluetooth отозван."); }
    }
    private BluetoothGattCharacteristic info(UUID id) {
        BluetoothGattService s = gatt.getService(INFO); return s == null ? null : s.getCharacteristic(id);
    }
    private void services(int result) {
        if (result != 0) { fail("Не удалось получить список Bluetooth-сервисов."); return; }
        BluetoothGattService s = gatt.getService(SERVICE);
        stateChar = s == null ? null : s.getCharacteristic(STATE);
        commandChar = s == null ? null : s.getCharacteristic(CONTROL);
        if (info(MODEL) == null || stateChar == null || commandChar == null
                || (stateChar.getProperties() & BluetoothGattCharacteristic.PROPERTY_READ) == 0
                || (commandChar.getProperties() & BluetoothGattCharacteristic.PROPERTY_WRITE) == 0) {
            fail("Устройство не предоставило совместимый сервис управления Deep."); return;
        }
        hasSettings = gatt.getService(SETTINGS) != null;
        read(info(MODEL));
    }

    private void received(UUID id, byte[] raw, int result) {
        if (!id.equals(reading)) return;
        reading = null; handler.removeCallbacks(timeout);
        if (result != 0 && !id.equals(FW) && !id.equals(HW)) { fail("Ошибка чтения Bluetooth ("+result+")."); return; }
        if (!id.equals(STATE)) {
            String text = result == 0 && raw != null ? new String(raw, StandardCharsets.US_ASCII).replace("\u0000","").trim() : "";
            if (id.equals(MODEL)) {
                if (!"deep.n".equals(text) && !"deep.r".equals(text)) {
                    fail("Устройство не распознано как deep.n или deep.r."); return;
                }
                model = text;
            }
            if (id.equals(FW)) firmware = text;
            if (id.equals(HW)) hardware = text;
            if (id.equals(MODEL) && info(FW) != null) read(info(FW));
            else if (!id.equals(HW) && info(HW) != null) read(info(HW));
            else read(stateChar);
            return;
        }
        try { state = new Protocol.State(raw); } catch (IllegalArgumentException e) { fail(e.getMessage()); return; }
        status = "На связи";
        if (!state.active() || state.id != localId || state.mode == 0xbb) localId = -1;
        if (command != null && !sent) {
            if ((expectedId < 0 && (!state.active() || state.id != stopId)) || (expectedId >= 0 && state.active())) {
                command = null; message = "Состояние изменилось. Проверьте кубик.";
            } else {
                writing = true; arm(7000);
                commandChar.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT);
                commandChar.setValue(command);
                try { if (!gatt.writeCharacteristic(commandChar)) { fail("Не удалось отправить команду."); return; } }
                catch (SecurityException e) { fail("Доступ к Bluetooth отозван."); return; }
                changed.run(); return;
            }
        } else if (command != null) {
            boolean confirmed = expectedId < 0 ? !state.active()
                    : state.mode == 0xaa && state.id == expectedId && state.power == expectedPower;
            if (confirmed) {
                if (expectedId >= 0) { localId = expectedId; localStart = SystemClock.elapsedRealtime(); localSeconds = expectedSeconds; }
                command = null; message = expectedId < 0 ? "Сеанс остановлен." : "Кубик подтвердил запуск.";
            } else if (SystemClock.elapsedRealtime() >= confirmUntil) {
                message = "Кубик не подтвердил команду."; command = null;
            }
        }
        changed.run(); handler.postDelayed(poll, busy() ? 400 : 1500);
    }

    private final BluetoothGattCallback callbacks = new BluetoothGattCallback() {
        void post(BluetoothGatt source, Runnable action) {
            handler.post(() -> { if (source == gatt) action.run(); });
        }
        @Override public void onConnectionStateChange(BluetoothGatt g, int result, int next) {
            post(g, () -> {
                if (result != 0 || next == BluetoothProfile.STATE_DISCONNECTED) { fail("Соединение прервано. Подключитесь снова."); return; }
                if (next == BluetoothProfile.STATE_CONNECTED) {
                    status = "Проверка кубика…"; changed.run(); arm(9000);
                    try { if (!g.discoverServices()) fail("Не удалось прочитать сервисы."); }
                    catch (SecurityException e) { fail("Доступ к Bluetooth отозван."); }
                }
            });
        }
        @Override public void onServicesDiscovered(BluetoothGatt g, int status) { post(g, () -> services(status)); }
        @Override public void onCharacteristicRead(BluetoothGatt g, BluetoothGattCharacteristic c, int status) {
            byte[] v = c.getValue(); final byte[] copy = v == null ? null : v.clone();
            post(g, () -> received(c.getUuid(),copy,status));
        }
        @Override public void onCharacteristicRead(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] v,int status) {
            post(g, () -> received(c.getUuid(),v,status));
        }
        @Override public void onCharacteristicWrite(BluetoothGatt g, BluetoothGattCharacteristic c, int status) {
            post(g, () -> {
                if (!writing || !CONTROL.equals(c.getUuid())) return;
                writing = false; handler.removeCallbacks(timeout);
                if (status != 0) { fail("Ошибка записи Bluetooth ("+status+"). Проверьте состояние кубика."); return; }
                sent = true; confirmUntil = SystemClock.elapsedRealtime()+5500; handler.postDelayed(poll,250);
            });
        }
    };
}
