package io.deepcontrol.mobile;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.time.LocalTime;
import java.time.ZonedDateTime;

final class Protocol {
    static final int[] POWERS = {0, 127, 255};
    static final int[] HOURS = {1, 2, 4, 6, 8, 9, 10, 12};
    static final int[][] SLEEP = {{0,32},{40,1},{700,1},{701,2},{830,2},{1000,40}};
    static final int[][] BEAR = {{0,32},{40,1},{500,1},{501,2},{960,2},{1000,40}};

    static final int[][] DREAM_KIT = {{0,32},{40,2},{300,2},{400,16},{600,16},{800,32},{1000,32}};
    static final int[][] DREAMCATCHER = {{0,32},{40,2},{300,2},{340,8},{460,8},{500,4},
            {570,4},{650,14},{800,14},{840,11},{920,11},{1000,40}};

    static int[][] profile(int id) {
        switch (id) {
            case 1: return SLEEP;
            case 10: return BEAR;
            case 3: return DREAM_KIT;
            case 11: return DREAMCATCHER;
            default: return null;
        }
    }

    static boolean supportsStart(String model, int id) {
        if ("deep.n".equals(model)) return id == 1 || id == 10;
        return "deep.r".equals(model) && profile(id) != null;
    }

    static double frequency(int[][] points, double fraction) {
        double x = Math.max(0, Math.min(1, fraction)) * 1000;
        for (int i = 1; i < points.length; i++) {
            int[] a = points[i-1], b = points[i];
            if (x <= b[0]) return a[1] + (b[1]-a[1]) * (x-a[0]) / (b[0]-a[0]);
        }
        return points[points.length-1][1];
    }

    static int untilWake(int minute, ZonedDateTime now) {
        LocalTime time = LocalTime.of(minute / 60, minute % 60);
        ZonedDateTime end = now.toLocalDate().atTime(time).atZone(now.getZone());
        if (!end.isAfter(now)) end = now.toLocalDate().plusDays(1).atTime(time).atZone(now.getZone());
        long seconds = end.toEpochSecond() - now.toEpochSecond();
        if (seconds < 3600 || seconds > 86400)
            throw new IllegalArgumentException("До подъёма должно оставаться от 1 до 24 часов.");
        return (int) seconds;
    }

    static byte[] start(String model, int id, int power, int seconds) {
        if (!supportsStart(model,id) || (power != 0 && power != 127 && power != 255)
                || seconds < 3600 || seconds > 86400) throw new IllegalArgumentException("Проверьте параметры сеанса.");
        int side;
        switch (id) {
            case 1: side = 1; break;
            case 10: side = 2; break;
            case 3: side = 3; break;
            case 11: side = 4; break;
            default: throw new IllegalArgumentException("Неизвестная программа сна.");
        }
        return ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).put((byte)0x1a).put((byte)id)
                .put((byte)power).put((byte)side).putInt(seconds).array();
    }

    static final class State {
        final int mode, id, power, percent, total, elapsed;
        State(byte[] raw) {
            if (raw == null || raw.length != 12) throw new IllegalArgumentException("Неизвестный ответ кубика.");
            ByteBuffer b = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
            mode = b.get() & 255; id = b.get() & 255; power = b.get() & 255; percent = b.get() & 255;
            total = b.getInt(); elapsed = b.getInt();
            if (mode != 0 && mode != 0xaa && mode != 0xbb) throw new IllegalArgumentException("Неизвестный режим кубика.");
        }
        boolean active() { return mode != 0; }
        boolean hasTimer() {
            return active() && total > 0 && total <= 86400 && elapsed >= 0 && elapsed <= total
                    && (percent > 100 || Math.abs(100.0 * elapsed / total - percent) <= 1);
        }
    }
}
