package com.subtleclock;

import android.content.Context;
import android.util.Log;
import android.view.KeyEvent;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Tiny HTTP server for the phone settings page (same Wi-Fi only).
 *   GET  /           the page (res/raw/phone.html)
 *   GET  /api/state  current settings as JSON
 *   POST /api/set    form fields: enabled, corner, size, opacity, shortcut
 * POSTs must carry the header "X-Clock: 1": a browser won't send a custom header
 * cross-site without a preflight we never answer, so other web pages can't change settings.
 */
final class WebServer {
    static final int PORT = 8765;
    private static final String TAG = "SubtleClock";

    private final Context ctx;
    private volatile ServerSocket server;
    private Thread acceptThread;

    WebServer(Context ctx) { this.ctx = ctx; }

    void start() {
        acceptThread = new Thread(new Runnable() {
            @Override public void run() { acceptLoop(); }
        }, "clock-web");
        acceptThread.setDaemon(true);
        acceptThread.start();
    }

    void stop() {
        ServerSocket s = server;
        server = null;
        if (s != null) try { s.close(); } catch (IOException ignored) {}
    }

    private void acceptLoop() {
        // Retry binding for a little while in case the previous service instance still holds the port.
        for (int attempt = 0; attempt < 10 && server == null; attempt++) {
            try {
                ServerSocket s = new ServerSocket();
                s.setReuseAddress(true);
                s.bind(new InetSocketAddress(PORT));
                server = s;
            } catch (IOException e) {
                Log.w(TAG, "Web server bind failed, retrying: " + e);
                try { Thread.sleep(1000); } catch (InterruptedException ie) { return; }
            }
        }
        Log.d(TAG, "Phone page at " + url());
        while (server != null) {
            try {
                final Socket c = server.accept();
                Thread t = new Thread(new Runnable() {
                    @Override public void run() { handle(c); }
                }, "clock-web-conn");
                t.setDaemon(true);
                t.start();
            } catch (IOException e) {
                if (server != null) Log.w(TAG, "accept failed: " + e);
            }
        }
    }

    private void handle(Socket c) {
        try {
            c.setSoTimeout(5000);
            InputStream in = c.getInputStream();
            String requestLine = readLine(in);
            if (requestLine == null) return;
            String[] parts = requestLine.split(" ");
            if (parts.length < 2) return;
            String method = parts[0], path = parts[1];
            int q = path.indexOf('?');
            if (q >= 0) path = path.substring(0, q);

            Map<String, String> headers = new HashMap<String, String>();
            String line;
            while ((line = readLine(in)) != null && !line.isEmpty()) {
                int colon = line.indexOf(':');
                if (colon > 0) headers.put(line.substring(0, colon).trim().toLowerCase(), line.substring(colon + 1).trim());
            }
            int len = 0;
            try { len = Integer.parseInt(headers.containsKey("content-length") ? headers.get("content-length") : "0"); }
            catch (NumberFormatException ignored) {}
            byte[] body = new byte[Math.min(Math.max(len, 0), 4096)];
            int read = 0;
            while (read < body.length) {
                int n = in.read(body, read, body.length - read);
                if (n < 0) break;
                read += n;
            }

            OutputStream out = c.getOutputStream();
            if ("GET".equals(method) && ("/".equals(path) || "/index.html".equals(path))) {
                send(out, 200, "text/html; charset=utf-8", page());
            } else if ("GET".equals(method) && "/api/state".equals(path)) {
                send(out, 200, "application/json", state().getBytes("UTF-8"));
            } else if ("POST".equals(method) && "/api/set".equals(path)) {
                if (!"1".equals(headers.get("x-clock"))) {
                    send(out, 403, "text/plain", "forbidden".getBytes("UTF-8"));
                } else {
                    apply(new String(body, 0, read, "UTF-8"));
                    send(out, 200, "application/json", state().getBytes("UTF-8"));
                }
            } else {
                send(out, 404, "text/plain", "not found".getBytes("UTF-8"));
            }
        } catch (Exception e) {
            Log.w(TAG, "request failed: " + e);
        } finally {
            try { c.close(); } catch (IOException ignored) {}
        }
    }

    /** Apply form fields like "corner=2&size=1". Unknown or out-of-range values are ignored. */
    private void apply(String form) throws Exception {
        for (String pair : form.split("&")) {
            int eq = pair.indexOf('=');
            if (eq <= 0) continue;
            String k = URLDecoder.decode(pair.substring(0, eq), "UTF-8");
            String v = URLDecoder.decode(pair.substring(eq + 1), "UTF-8");
            int n;
            try { n = Integer.parseInt(v); } catch (NumberFormatException e) { continue; }
            if ("enabled".equals(k)) Prefs.setEnabled(ctx, n != 0);
            else if ("corner".equals(k) && n >= 0 && n < Prefs.CORNERS.length) Prefs.setCorner(ctx, n);
            else if ("size".equals(k) && n >= 0 && n < Prefs.SIZES_SP.length) Prefs.setSize(ctx, n);
            else if ("opacity".equals(k) && n >= 0 && n < Prefs.OPACITY_PCT.length) Prefs.setOpacity(ctx, n);
            // From the phone only "off", "hold Back" or the TV-picked button can be chosen.
            else if ("shortcut".equals(k) && (n == 0 || n == KeyEvent.KEYCODE_BACK || n == Prefs.shortcutKey(ctx)))
                Prefs.setShortcutKey(ctx, n);
        }
    }

    private String state() throws Exception {
        JSONObject o = new JSONObject();
        o.put("enabled", Prefs.enabled(ctx));
        o.put("corner", Prefs.corner(ctx));
        o.put("size", Prefs.size(ctx));
        o.put("opacity", Prefs.opacity(ctx));
        int key = Prefs.shortcutKey(ctx);
        o.put("shortcut", key);
        o.put("shortcutName", key == 0 ? "" : MainActivity.keyName(key));
        o.put("backKey", KeyEvent.KEYCODE_BACK);
        o.put("corners", new JSONArray(java.util.Arrays.asList(Prefs.CORNERS)));
        o.put("sizes", new JSONArray(java.util.Arrays.asList(Prefs.SIZE_NAMES)));
        JSONArray op = new JSONArray();
        for (int p : Prefs.OPACITY_PCT) op.put(p);
        o.put("opacities", op);
        return o.toString();
    }

    private byte[] page() throws IOException {
        InputStream in = ctx.getResources().openRawResource(R.raw.phone);
        try {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            return b.toByteArray();
        } finally {
            in.close();
        }
    }

    private static void send(OutputStream out, int code, String type, byte[] body) throws IOException {
        String reason = code == 200 ? "OK" : code == 403 ? "Forbidden" : "Not Found";
        String head = "HTTP/1.1 " + code + " " + reason + "\r\n"
                + "Content-Type: " + type + "\r\n"
                + "Content-Length: " + body.length + "\r\n"
                + "Cache-Control: no-store\r\n"
                + "Connection: close\r\n\r\n";
        out.write(head.getBytes("UTF-8"));
        out.write(body);
        out.flush();
    }

    private static String readLine(InputStream in) throws IOException {
        StringBuilder sb = new StringBuilder();
        int ch;
        while ((ch = in.read()) >= 0) {
            if (ch == '\n') return sb.toString();
            if (ch != '\r') sb.append((char) ch);
            if (sb.length() > 8192) throw new IOException("line too long");
        }
        return sb.length() > 0 ? sb.toString() : null;
    }

    /** "http://192.168.1.20:8765", or null when the TV has no network address. */
    static String url() {
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a instanceof Inet4Address && !a.isLoopbackAddress()) {
                        return "http://" + a.getHostAddress() + ":" + PORT;
                    }
                }
            }
        } catch (Exception ignored) {}
        return null;
    }
}
