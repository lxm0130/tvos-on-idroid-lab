// SPDX-License-Identifier: GPL-3.0-or-later
package dev.lab.tvdrop;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Minimal spec-compliant Apple Binary Property List (bplist00) decoder and encoder
 * for patching launchd.plist directly on Android without Python.
 */
final class Bplist {
    private Bplist() { }

    static final class RealValue {
        final int width; // 4 or 8
        final double value;
        RealValue(int width, double value) {
            this.width = width;
            this.value = value;
        }
    }

    static final class DateValue {
        final double secondsSince2001;
        DateValue(double s) {
            this.secondsSince2001 = s;
        }
    }

    static final class UidValue {
        final long value;
        UidValue(long v) {
            this.value = v;
        }
    }

    @SuppressWarnings("unchecked")
    static byte[] injectLaunchDaemon(byte[] launchdBytes, String key, String toolPath, String logPath)
            throws IOException {
        Object root = decode(launchdBytes);
        if (!(root instanceof Map)) {
            throw new IOException("launchd.plist 根节点不是字典");
        }
        Map<String, Object> rootMap = (Map<String, Object>) root;
        Object daemonsObj = rootMap.get("LaunchDaemons");
        if (!(daemonsObj instanceof Map)) {
            throw new IOException("launchd.plist 缺少 LaunchDaemons");
        }
        Map<String, Object> daemons = (Map<String, Object>) daemonsObj;
        if (daemons.containsKey(key)) {
            throw new IOException("LaunchDaemons 中已存在 TV Drop 任务，请先执行「恢复启动配置」");
        }
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("Label", "dev.lab.tvdrop");
        entry.put("UserName", "mobile");
        entry.put("RunAtLoad", Boolean.TRUE);
        entry.put("POSIXSpawnType", "Interactive");
        List<Object> args = new ArrayList<>();
        args.add(toolPath);
        entry.put("ProgramArguments", args);
        entry.put("StandardOutPath", logPath);
        entry.put("StandardErrorPath", logPath);
        daemons.put(key, entry);
        return encode(rootMap);
    }

    static Object decode(byte[] data) throws IOException {
        if (data == null || data.length < 40) {
            throw new IOException("bplist 数据过短");
        }
        byte[] magic = {'b', 'p', 'l', 'i', 's', 't', '0', '0'};
        for (int i = 0; i < 8; i++) {
            if (data[i] != magic[i]) {
                throw new IOException("不是 bplist00 格式");
            }
        }
        int trailer = data.length - 32;
        int offsetSize = data[trailer + 6] & 0xff;
        int refSize = data[trailer + 7] & 0xff;
        int numObjects = (int) readUnsigned(data, trailer + 8, 8);
        int topObject = (int) readUnsigned(data, trailer + 16, 8);
        int offsetTableStart = (int) readUnsigned(data, trailer + 24, 8);
        long[] offsets = new long[numObjects];
        for (int i = 0; i < numObjects; i++) {
            offsets[i] = readUnsigned(data, offsetTableStart + i * offsetSize, offsetSize);
        }
        return decodeObject(data, offsets, refSize, topObject);
    }

    private static Object decodeObject(byte[] data, long[] offsets, int refSize, int idx)
            throws IOException {
        int pos = (int) offsets[idx];
        int marker = data[pos] & 0xff;
        int high = marker & 0xf0;
        int low = marker & 0x0f;
        if (high == 0x00) {
            if (low == 0x08) return Boolean.FALSE;
            if (low == 0x09) return Boolean.TRUE;
            return null;
        }
        if (high == 0x10) {
            int nBytes = 1 << low;
            if (nBytes == 16) {
                return readUnsigned(data, pos + 1, 8) == 0
                        ? readUnsigned(data, pos + 9, 8)
                        : Long.valueOf(ByteBuffer.wrap(data, pos + 9, 8).getLong());
            }
            return readSigned(data, pos + 1, nBytes);
        }
        if (high == 0x20) {
            int nBytes = 1 << low;
            if (nBytes == 4) {
                return new RealValue(4, ByteBuffer.wrap(data, pos + 1, 4).getFloat());
            }
            return new RealValue(8, ByteBuffer.wrap(data, pos + 1, 8).getDouble());
        }
        if (high == 0x30) {
            return new DateValue(ByteBuffer.wrap(data, pos + 1, 8).getDouble());
        }
        if (high == 0x40) {
            int[] next = new int[1];
            int len = readLength(data, pos, low, next);
            return Arrays.copyOfRange(data, next[0], next[0] + len);
        }
        if (high == 0x50) {
            int[] next = new int[1];
            int len = readLength(data, pos, low, next);
            return new String(data, next[0], len, StandardCharsets.US_ASCII);
        }
        if (high == 0x60) {
            int[] next = new int[1];
            int len = readLength(data, pos, low, next);
            return new String(data, next[0], len * 2, StandardCharsets.UTF_16BE);
        }
        if (high == 0x80) {
            int nBytes = low + 1;
            return new UidValue(readUnsigned(data, pos + 1, nBytes));
        }
        if (high == 0xa0 || high == 0xc0) {
            int[] next = new int[1];
            int count = readLength(data, pos, low, next);
            List<Object> list = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                int ref = (int) readUnsigned(data, next[0] + i * refSize, refSize);
                list.add(decodeObject(data, offsets, refSize, ref));
            }
            return list;
        }
        if (high == 0xd0) {
            int[] next = new int[1];
            int count = readLength(data, pos, low, next);
            int keyStart = next[0];
            int valStart = keyStart + count * refSize;
            Map<String, Object> map = new LinkedHashMap<>(count);
            for (int i = 0; i < count; i++) {
                int kRef = (int) readUnsigned(data, keyStart + i * refSize, refSize);
                int vRef = (int) readUnsigned(data, valStart + i * refSize, refSize);
                Object k = decodeObject(data, offsets, refSize, kRef);
                Object v = decodeObject(data, offsets, refSize, vRef);
                map.put(String.valueOf(k), v);
            }
            return map;
        }
        throw new IOException("不支持的 bplist 对象标记: 0x" + Integer.toHexString(marker));
    }

    private static int readLength(byte[] data, int pos, int low, int[] next) throws IOException {
        if (low != 0x0f) {
            next[0] = pos + 1;
            return low;
        }
        int intMarker = data[pos + 1] & 0xff;
        if ((intMarker & 0xf0) != 0x10) {
            throw new IOException("无效 bplist 长度字段");
        }
        int width = 1 << (intMarker & 0x0f);
        next[0] = pos + 2 + width;
        return (int) readUnsigned(data, pos + 2, width);
    }

    private static long readUnsigned(byte[] data, int pos, int size) {
        long v = 0;
        for (int i = 0; i < size; i++) {
            v = (v << 8) | (data[pos + i] & 0xffL);
        }
        return v;
    }

    private static long readSigned(byte[] data, int pos, int size) {
        if (size == 8) {
            return readUnsigned(data, pos, 8);
        }
        long v = 0;
        for (int i = 0; i < size; i++) {
            v = (v << 8) | (data[pos + i] & 0xffL);
        }
        return v;
    }

    static byte[] encode(Object root) throws IOException {
        List<Object> objects = new ArrayList<>();
        Map<Object, Integer> dedup = new java.util.HashMap<>();
        Map<Object, Integer> objIds = new IdentityHashMap<>();
        flatten(root, objects, dedup, objIds);

        int numObjects = objects.size();
        int refSize = byteWidth(numObjects);

        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write("bplist00".getBytes(StandardCharsets.US_ASCII));
        long[] offsets = new long[numObjects];

        for (int i = 0; i < numObjects; i++) {
            offsets[i] = body.size();
            Object obj = objects.get(i);
            writeObject(body, obj, objIds, refSize);
        }

        long offsetTableStart = body.size();
        int offsetSize = byteWidth(offsetTableStart);
        for (int i = 0; i < numObjects; i++) {
            writeUnsigned(body, offsets[i], offsetSize);
        }

        // 32-byte trailer
        body.write(new byte[6]);
        body.write(offsetSize);
        body.write(refSize);
        writeUnsigned(body, numObjects, 8);
        writeUnsigned(body, objIds.get(root), 8);
        writeUnsigned(body, offsetTableStart, 8);
        return body.toByteArray();
    }

    @SuppressWarnings("unchecked")
    private static int flatten(Object obj, List<Object> objects, Map<Object, Integer> dedup,
                               Map<Object, Integer> objIds) {
        if (obj == null) {
            Integer existing = dedup.get(NULL_SENTINEL);
            if (existing != null) return existing;
            int id = objects.size();
            objects.add(null);
            dedup.put(NULL_SENTINEL, id);
            return id;
        }
        if (obj instanceof Boolean || obj instanceof String || obj instanceof Long || obj instanceof Integer) {
            Integer existing = dedup.get(obj);
            if (existing != null) {
                objIds.put(obj, existing);
                return existing;
            }
            int id = objects.size();
            objects.add(obj);
            dedup.put(obj, id);
            objIds.put(obj, id);
            return id;
        }
        Integer existingId = objIds.get(obj);
        if (existingId != null) return existingId;

        int id = objects.size();
        objects.add(obj);
        objIds.put(obj, id);

        if (obj instanceof List) {
            for (Object item : (List<Object>) obj) {
                flatten(item, objects, dedup, objIds);
            }
        } else if (obj instanceof Map) {
            Map<String, Object> map = (Map<String, Object>) obj;
            for (String k : map.keySet()) {
                flatten(k, objects, dedup, objIds);
            }
            for (Object v : map.values()) {
                flatten(v, objects, dedup, objIds);
            }
        }
        return id;
    }

    private static final Object NULL_SENTINEL = new Object();

    @SuppressWarnings("unchecked")
    private static void writeObject(ByteArrayOutputStream out, Object obj, Map<Object, Integer> objIds,
                                    int refSize) throws IOException {
        if (obj == null) {
            out.write(0x00);
        } else if (obj instanceof Boolean) {
            out.write(((Boolean) obj) ? 0x09 : 0x08);
        } else if (obj instanceof Long || obj instanceof Integer) {
            long v = ((Number) obj).longValue();
            if (v >= 0 && v <= 0xffL) {
                out.write(0x10);
                out.write((int) v);
            } else if (v >= 0 && v <= 0xffffL) {
                out.write(0x11);
                writeUnsigned(out, v, 2);
            } else if (v >= 0 && v <= 0xffffffffL) {
                out.write(0x12);
                writeUnsigned(out, v, 4);
            } else {
                out.write(0x13);
                writeUnsigned(out, v, 8);
            }
        } else if (obj instanceof RealValue) {
            RealValue r = (RealValue) obj;
            if (r.width == 4) {
                out.write(0x22);
                out.write(ByteBuffer.allocate(4).putFloat((float) r.value).array());
            } else {
                out.write(0x23);
                out.write(ByteBuffer.allocate(8).putDouble(r.value).array());
            }
        } else if (obj instanceof DateValue) {
            out.write(0x33);
            out.write(ByteBuffer.allocate(8).putDouble(((DateValue) obj).secondsSince2001).array());
        } else if (obj instanceof byte[]) {
            byte[] data = (byte[]) obj;
            writeHeader(out, 0x40, data.length);
            out.write(data);
        } else if (obj instanceof String) {
            String s = (String) obj;
            if (isAscii(s)) {
                byte[] b = s.getBytes(StandardCharsets.US_ASCII);
                writeHeader(out, 0x50, b.length);
                out.write(b);
            } else {
                byte[] b = s.getBytes(StandardCharsets.UTF_16BE);
                writeHeader(out, 0x60, s.length());
                out.write(b);
            }
        } else if (obj instanceof UidValue) {
            long v = ((UidValue) obj).value;
            int w = byteWidth(v);
            out.write(0x80 | (w - 1));
            writeUnsigned(out, v, w);
        } else if (obj instanceof List) {
            List<Object> list = (List<Object>) obj;
            writeHeader(out, 0xa0, list.size());
            for (Object item : list) {
                writeUnsigned(out, objIds.get(item), refSize);
            }
        } else if (obj instanceof Map) {
            Map<String, Object> map = (Map<String, Object>) obj;
            writeHeader(out, 0xd0, map.size());
            for (String k : map.keySet()) {
                writeUnsigned(out, objIds.get(k), refSize);
            }
            for (Object v : map.values()) {
                writeUnsigned(out, objIds.get(v), refSize);
            }
        } else {
            throw new IOException("无法编码对象类型: " + obj.getClass().getName());
        }
    }

    private static void writeHeader(ByteArrayOutputStream out, int typeHigh, int count) throws IOException {
        if (count < 15) {
            out.write(typeHigh | count);
        } else {
            out.write(typeHigh | 0x0f);
            if (count <= 0xff) {
                out.write(0x10);
                out.write(count);
            } else if (count <= 0xffff) {
                out.write(0x11);
                writeUnsigned(out, count, 2);
            } else {
                out.write(0x12);
                writeUnsigned(out, count, 4);
            }
        }
    }

    private static void writeUnsigned(ByteArrayOutputStream out, long value, int width) {
        for (int i = width - 1; i >= 0; i--) {
            out.write((int) ((value >>> (i * 8)) & 0xffL));
        }
    }

    private static int byteWidth(long maxVal) {
        if (maxVal <= 0xffL) return 1;
        if (maxVal <= 0xffffL) return 2;
        if (maxVal <= 0xffffffffL) return 4;
        return 8;
    }

    private static boolean isAscii(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) > 0x7f) return false;
        }
        return true;
    }
}
