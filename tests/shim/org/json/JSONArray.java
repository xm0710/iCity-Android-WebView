package org.json;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 测试用极简 org.json 替身（见 JSONObject 注释）。 */
public class JSONArray {

    private final List<Object> list;

    public JSONArray(String json) {
        Object o = JSONObject.Json.parse(json);
        if (!(o instanceof List)) throw new IllegalArgumentException("not an array");
        @SuppressWarnings("unchecked")
        List<Object> l = (List<Object>) o;
        this.list = l;
    }

    JSONArray(List<Object> l) {
        this.list = l;
    }

    public int length() {
        return list.size();
    }

    public String optString(int i, String def) {
        if (i < 0 || i >= list.size()) return def;
        Object v = list.get(i);
        return v instanceof String ? (String) v : def;
    }

    public String optString(int i) {
        return optString(i, "");
    }

    public JSONObject optJSONObject(int i) {
        if (i < 0 || i >= list.size()) return null;
        Object v = list.get(i);
        if (v instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> m = (Map<String, Object>) v;
            return new JSONObject(m);
        }
        return null;
    }

    public static final class JSONException extends RuntimeException {
        public JSONException(String m) {
            super(m);
        }
    }
}
