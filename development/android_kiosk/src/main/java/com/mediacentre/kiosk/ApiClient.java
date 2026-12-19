package com.mediacentre.kiosk;

import android.os.AsyncTask;
import android.os.SystemClock;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

public class ApiClient {

    public interface Callback {
        void onSuccess(String response);
        void onError(String error);
    }

    public static class RequestMetrics {
        public long uiReqStartMs;
        public long bgStartMs;
        public long sockStartMs;
        public long sockConnectedMs;
        public long bgNetDoneMs;
        public long uiRespEndMs;

        public long getTabletPreNetMs() {
            if (sockStartMs > 0 && uiReqStartMs > 0) {
                return Math.max(0L, sockStartMs - uiReqStartMs);
            }
            if (bgStartMs > 0 && uiReqStartMs > 0) {
                return Math.max(0L, bgStartMs - uiReqStartMs);
            }
            return 0L;
        }

        public long getTcpRttMs() {
            if (sockConnectedMs > 0 && sockStartMs > 0) {
                return Math.max(0L, sockConnectedMs - sockStartMs);
            }
            return 0L;
        }

        public long getHttpRoundTripMs() {
            if (bgNetDoneMs > 0 && sockConnectedMs > 0) {
                return Math.max(0L, bgNetDoneMs - sockConnectedMs);
            }
            if (bgNetDoneMs > 0 && sockStartMs > 0) {
                return Math.max(0L, bgNetDoneMs - sockStartMs);
            }
            return 0L;
        }

        public long getTabletPostNetMs() {
            if (uiRespEndMs > 0 && bgNetDoneMs > 0) {
                return Math.max(0L, uiRespEndMs - bgNetDoneMs);
            }
            return 0L;
        }

        public long getTotalMs() {
            if (uiRespEndMs > 0 && uiReqStartMs > 0) {
                return Math.max(0L, uiRespEndMs - uiReqStartMs);
            }
            return 0L;
        }
    }

    public interface TimedCallback {
        void onSuccess(String response, RequestMetrics metrics);
        void onError(String error, RequestMetrics metrics);
    }

    private String baseUrl;

    public ApiClient(String ip) {
        this.baseUrl = "http://" + ip + ":8080";
    }

    public void get(final String endpoint, final Callback callback) {
        executeRequest(endpoint, callback, null);
    }

    public void getTimed(final String endpoint, final TimedCallback timedCallback) {
        executeRequest(endpoint, null, timedCallback);
    }

    private void executeRequest(final String endpoint, final Callback callback, final TimedCallback timedCallback) {
        final RequestMetrics metrics = new RequestMetrics();
        metrics.uiReqStartMs = SystemClock.elapsedRealtime();
        new AsyncTask<Void, Void, String[]>() {
            @Override
            protected String[] doInBackground(Void... params) {
                metrics.bgStartMs = SystemClock.elapsedRealtime();
                HttpURLConnection conn = null;
                InputStream is = null;
                BufferedReader reader = null;
                try {
                    String finalEndpoint = endpoint + (endpoint.contains("?") ? "&" : "?") + "t=" + System.currentTimeMillis();
                    URL url = new URL(baseUrl + finalEndpoint);
                    conn = (HttpURLConnection) url.openConnection();
                    conn.setRequestMethod("GET");
                    conn.setUseCaches(false);
                    conn.setRequestProperty("Connection", "close");
                    conn.setConnectTimeout(30000);
                    conn.setReadTimeout(30000);

                    metrics.sockStartMs = SystemClock.elapsedRealtime();
                    conn.connect();
                    metrics.sockConnectedMs = SystemClock.elapsedRealtime();

                    int code = conn.getResponseCode();
                    is = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
                    if (is == null) {
                        metrics.bgNetDoneMs = SystemClock.elapsedRealtime();
                        return new String[]{"error", "No response body from server"};
                    }
                    reader = new BufferedReader(new InputStreamReader(is, "UTF-8"));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    int totalChars = 0;
                    final int MAX_SAFE_CHARS = 2 * 1024 * 1024; // 2MB safety ceiling for Android 2.3 Dalvik heap
                    while ((line = reader.readLine()) != null) {
                        totalChars += line.length();
                        if (totalChars > MAX_SAFE_CHARS) {
                            metrics.bgNetDoneMs = SystemClock.elapsedRealtime();
                            return new String[]{"error", "Response too large (>2MB)"};
                        }
                        sb.append(line);
                    }
                    metrics.bgNetDoneMs = SystemClock.elapsedRealtime();

                    String body = sb.toString();
                    if (code >= 200 && code < 300) {
                        return new String[]{"ok", body};
                    } else {
                        return new String[]{"error", body.isEmpty() ? "HTTP error " + code : body};
                    }
                } catch (OutOfMemoryError oom) {
                    metrics.bgNetDoneMs = SystemClock.elapsedRealtime();
                    System.gc();
                    return new String[]{"error", "Device low on memory: response too large"};
                } catch (Throwable e) {
                    metrics.bgNetDoneMs = SystemClock.elapsedRealtime();
                    String msg = e.getMessage();
                    if (msg == null || msg.trim().isEmpty()) {
                        msg = "Network error: " + e.getClass().getSimpleName();
                    }
                    return new String[]{"error", msg};
                } finally {
                    if (reader != null) {
                        try { reader.close(); } catch (Exception ignored) {}
                    }
                    if (is != null) {
                        try { is.close(); } catch (Exception ignored) {}
                    }
                    if (conn != null) {
                        try { conn.disconnect(); } catch (Exception ignored) {}
                    }
                }
            }

            @Override
            protected void onPostExecute(String[] result) {
                metrics.uiRespEndMs = SystemClock.elapsedRealtime();
                boolean ok = result != null && result.length >= 2 && "ok".equals(result[0]);
                String payload = (result != null && result.length >= 2 && result[1] != null)
                        ? result[1]
                        : (ok ? "" : "Network error");
                if (timedCallback != null) {
                    if (ok) {
                        timedCallback.onSuccess(payload, metrics);
                    } else {
                        timedCallback.onError(payload, metrics);
                    }
                } else if (callback != null) {
                    if (ok) {
                        callback.onSuccess(payload);
                    } else {
                        callback.onError(payload);
                    }
                }
            }
        }.execute();
    }
}
