package com.zhiyu.nativeapp;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** 角色卡数据：保持与原 Web 版一致的 zhiyu_agent_v1 结构，未知字段原样保留 */
public class Card {
    private static final String PREF = "zy_card";
    private static final String KEY = "json";

    public JSONObject root;
    private final SharedPreferences sp;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable saveTask = this::saveNow;

    public Card(Context c) {
        sp = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        root = parse(sp.getString(KEY, null));
    }

    private JSONObject parse(String s) {
        if (s != null && s.trim().length() > 0) {
            try { return new JSONObject(s); } catch (Exception ignored) { }
        }
        return blank();
    }

    public static JSONObject blank() {
        JSONObject d = new JSONObject();
        try {
            d.put("nickname", "");
            d.put("greeting", "");
            d.put("setting", "");
            d.put("user_setting", "");
            d.put("model", "auto");
            d.put("preset_dialogs", new JSONArray());
            d.put("agent_regex", new JSONArray());
            d.put("agent_regex_css", "");
            d.put("world_books", new JSONArray());
            d.put("temperature", 0.8);
            d.put("max_tokens", 4096);
            d.put("dialog_count", 100);
            d.put("tts_enabled", false);
            d.put("split_reply", false);
            JSONObject o = new JSONObject();
            o.put("spec", "zhiyu_agent_v1");
            o.put("spec_version", "1.0");
            o.put("data", d);
            return o;
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    public JSONObject data() {
        Object d = root.opt("data");
        if (d instanceof JSONObject) return (JSONObject) d;
        // 兼容扁平结构
        return root;
    }

    public String str(String k) {
        return data().optString(k, "");
    }

    public void put(String k, Object v) {
        try {
            data().put(k, v);
            schedule();
        } catch (JSONException ignored) { }
    }

    public JSONArray arr(String k) {
        JSONArray a = data().optJSONArray(k);
        if (a == null) { a = new JSONArray(); try { data().put(k, a); } catch (JSONException ignored) { } }
        return a;
    }

    public boolean flat() {
        return !(root.opt("data") instanceof JSONObject);
    }

    public String nickname() { return str("nickname"); }

    public void loadFrom(String text) throws JSONException {
        JSONObject o = new JSONObject(text);
        if (!(o.opt("data") instanceof JSONObject) && o.has("nickname")) {
            JSONObject wrap = blank();
            wrap.put("data", o);
            root = wrap;
        } else {
            root = o;
            if (root.opt("spec") == null) root.put("spec", "zhiyu_agent_v1");
        }
        schedule();
    }

    public String toJson() {
        try { return root.toString(2); } catch (Exception e) { return root.toString(); }
    }

    public void schedule() {
        h.removeCallbacks(saveTask);
        h.postDelayed(saveTask, 400);
    }

    public void saveNow() {
        sp.edit().putString(KEY, root.toString()).apply();
    }
}
