package com.icity.app;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * icity.ly 发日记 HTTP 提交器（v1.19）：照着站点发布框脚本的协议走——
 * 1) POST /activities 提交文字，拿到 activity_token；
 * 2) 逐张 POST /photos（multipart：photo[photo] + photo[activity_token]）。
 * 使用 WebView 的登录 Cookie 与页面 meta 里的 CSRF token，无需额外账号体系。
 */
final class ICityPoster {

    interface Callback {
        void done(boolean ok, String message);
    }

    private ICityPoster() {
    }

    static void post(final String cookie, final String csrf, final String submitPath,
                     final String photoPath, final String title, final String text,
                     final List<String> images, final Callback cb) {
        new Thread(() -> {
            try {
                String base = "https://icity.ly";
                String submitUrl = submitPath.startsWith("http") ? submitPath : base + submitPath;
                String photoUrl = photoPath != null && photoPath.startsWith("http") ? photoPath : base + photoPath;
                String token = postActivity(submitUrl, cookie, csrf, title, text);
                int failed = 0;
                if (images != null) {
                    for (int i = 0; i < images.size(); i++) {
                        try {
                            uploadPhoto(photoUrl, cookie, csrf, token, images.get(i), i);
                        } catch (Exception e) {
                            failed++;
                        }
                    }
                }
                String msg = failed == 0 ? "已发布日记" : "日记已发布，" + failed + " 张图片上传失败";
                cb.done(true, msg);
            } catch (Exception e) {
                String m = e.getMessage();
                cb.done(false, m == null || m.isEmpty() ? "发布失败，请检查网络或登录状态" : m);
            }
        }).start();
    }

    private static String postActivity(String url, String cookie, String csrf,
                                       String title, String text) throws Exception {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(25000);
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
            conn.setRequestProperty("Accept", "application/json, text/javascript, */*; q=0.01");
            conn.setRequestProperty("X-Requested-With", "XMLHttpRequest");
            conn.setRequestProperty("X-CSRF-Token", csrf == null ? "" : csrf);
            conn.setRequestProperty("Cookie", cookie == null ? "" : cookie);
            conn.setRequestProperty("Origin", "https://icity.ly");
            conn.setRequestProperty("Referer", "https://icity.ly/");
            String form = "utf8=%E2%9C%93"
                    + "&authenticity_token=" + enc(csrf == null ? "" : csrf)
                    + "&activity%5Bdata%5D%5Bcomment%5D=" + enc(text == null ? "" : text)
                    + "&activity%5Bdata%5D%5Btitle%5D=" + enc(title == null ? "" : title)
                    + "&activity%5Bdata%5D%5Buser_privacy%5D=1";
            byte[] data = form.getBytes(StandardCharsets.UTF_8);
            OutputStream os = conn.getOutputStream();
            os.write(data);
            os.flush();
            os.close();
            int code = conn.getResponseCode();
            String body = readBody(conn, code);
            if (code < 200 || code >= 300) {
                if (code == 401 || code == 403 || body.contains("users/sign_in")) {
                    throw new Exception("请先到首页登录 icity.ly 再发日记");
                }
                throw new Exception("发布失败（HTTP " + code + "）");
            }
            String token = "";
            try {
                JSONObject o = new JSONObject(body);
                token = o.optString("activity_token", "");
            } catch (Exception ignored) {
            }
            if (token.isEmpty()) {
                int i = body.indexOf("\"activity_token\"");
                if (i >= 0) {
                    int q1 = body.indexOf('"', body.indexOf(':', i) + 1);
                    int q2 = q1 >= 0 ? body.indexOf('"', q1 + 1) : -1;
                    if (q1 >= 0 && q2 > q1) token = body.substring(q1 + 1, q2);
                }
            }
            if (token.isEmpty()) {
                if (body.contains("users/sign_in") || body.contains("登录")) {
                    throw new Exception("请先到首页登录 icity.ly 再发日记");
                }
                throw new Exception("发布失败：服务端未返回发布凭证");
            }
            return token;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static void uploadPhoto(String url, String cookie, String csrf, String token,
                                    String path, int index) throws Exception {
        File f = new File(path);
        if (!f.exists()) throw new Exception("missing file");
        String low = path.toLowerCase();
        String ext = "jpg";
        int dot = low.lastIndexOf('.');
        if (dot >= 0 && dot < low.length() - 1) ext = low.substring(dot + 1);
        if (ext.length() > 5) ext = "jpg";
        String mime = ext.equals("png") ? "image/png" : (ext.equals("webp") ? "image/webp" : "image/jpeg");
        String boundary = "----iCityBoundary" + System.currentTimeMillis() + index;
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(60000);
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
            conn.setRequestProperty("Accept", "application/json, text/javascript, */*; q=0.01");
            conn.setRequestProperty("X-Requested-With", "XMLHttpRequest");
            conn.setRequestProperty("X-CSRF-Token", csrf == null ? "" : csrf);
            conn.setRequestProperty("Cookie", cookie == null ? "" : cookie);
            conn.setRequestProperty("Origin", "https://icity.ly");
            conn.setRequestProperty("Referer", "https://icity.ly/");
            OutputStream os = conn.getOutputStream();
            // 文件字段名与站点脚本保持一致：索引.扩展名
            String filename = index + "." + ext;
            os.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
            os.write(("Content-Disposition: form-data; name=\"photo[photo]\"; filename=\"" + filename + "\"\r\n")
                    .getBytes(StandardCharsets.UTF_8));
            os.write(("Content-Type: " + mime + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            FileInputStream in = new FileInputStream(f);
            try {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
            } finally {
                in.close();
            }
            os.write(("\r\n--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
            os.write("Content-Disposition: form-data; name=\"photo[activity_token]\"\r\n\r\n"
                    .getBytes(StandardCharsets.UTF_8));
            os.write((token == null ? "" : token).getBytes(StandardCharsets.UTF_8));
            os.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
            os.flush();
            os.close();
            int code = conn.getResponseCode();
            readBody(conn, code);
            if (code < 200 || code >= 300) throw new Exception("upload HTTP " + code);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String readBody(HttpURLConnection conn, int code) throws Exception {
        InputStream is = (code >= 200 && code < 400) ? conn.getInputStream() : conn.getErrorStream();
        if (is == null) return "";
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        try {
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) > 0) bo.write(buf, 0, n);
        } finally {
            is.close();
        }
        return new String(bo.toByteArray(), StandardCharsets.UTF_8);
    }

    private static String enc(String s) throws Exception {
        return java.net.URLEncoder.encode(s, "UTF-8");
    }
}