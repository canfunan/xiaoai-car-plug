package io.mo.xiaoaiplug.amap;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * 高德语音命令构造。
 *
 * 命令名取自 `DataAPI` 枚举的 `getMethod()`，参数按对应 Model 的
 * `@JsonFieldAnnotation(jsonFieldKey=...)` 填。
 *
 * 全部信息来自 Jovi 语音 14.8.9.15 内嵌 SDK 的反编译结果。
 *
 * 注：`JSONObject.put()` 在 Android 上声明抛 JSONException（受检），
 * 每个方法都要 try/catch —— 用 {@link #json()} 内部消化掉，保持调用侧干净。
 */
public final class AmapCommands {

    private AmapCommands() {}

    // ---------------- 命令名（DataAPI 枚举）----------------
    public static final String SEARCH_POI_INFO = "searchPoiInfo";
    public static final String SEARCH_TURN_PAGE = "searchTurnPage";
    public static final String SELECT_POI = "selectPoi";
    public static final String REQUEST_ROUTE = "requestRoute";
    public static final String REQUEST_ROUTE_PLAN = "requestRoutePlan";
    public static final String EXIT_NAVI = "exitNavi";
    public static final String GET_NAVI_STATUS = "getNaviStatus";
    public static final String GET_CURRENT_LOCATION_INFO = "getCurrentLocationInfo";
    public static final String GET_AMAP_STATUS = "getAmapStatus";
    public static final String GET_CURRENT_STATUS = "getCurrentStatus";
    public static final String MUTE = "mute";
    public static final String ADJUST_VOLUME = "adjustVolume";
    public static final String CANCEL = "cancel";
    public static final String PREVIEW_MAP = "previewMap";
    public static final String SET_TRAFFIC = "setTraffic";
    public static final String ADD_MID_POIS = "addMidPois";
    public static final String OPEN_FAVORITE_PAGE = "openFavoritePage";

    // ---------------- PoiSelector 类型 ----------------
    public static final int POI_TYPE_START = 0;
    public static final int POI_TYPE_MID = 1;
    public static final int POI_TYPE_END = 2;
    public static final int POI_TYPE_OTHER = 3;

    /** 搜索 POI。对应 VoiceQueryModel 的 keyword 字段。 */
    public static JSONObject searchPoi(String keyword) {
        return json().put("keyword", keyword);
    }

    public static JSONObject searchTurnPage(int page) {
        return json().put("page", page);
    }

    /**
     * 选中第 N 个候选。
     *
     * 对应 PoiSelector：type（0起/1途/2终/3其他）、index（从 1 开始）、loopIndex。
     */
    public static JSONObject selectPoi(int type, int index, int loopIndex) {
        return json()
                .put("type", type)
                .put("index", index)
                .put("loopIndex", loopIndex);
    }

    public static JSONObject requestRoute(int requestMode, String params) {
        JSONObject o = json().put("requestMode", requestMode);
        if (params != null && !params.isEmpty()) o.put("params", params);
        return o;
    }

    public static JSONObject exitNavi() { return json(); }

    public static JSONObject getNaviStatus() { return json(); }

    public static JSONObject getCurrentLocation() { return json(); }

    public static JSONObject mute(boolean on) {
        return json().put("mute", on ? 1 : 0);
    }

    public static JSONObject adjustVolume(int delta) {
        return json().put("volume", delta);
    }

    public static JSONObject previewMap(boolean on) {
        return json().put("preview", on ? 1 : 0);
    }

    public static JSONObject setTraffic(boolean on) {
        return json().put("traffic", on ? 1 : 0);
    }

    public static JSONObject empty() { return json(); }

    // ---------------- 内部 ----------------

    /**
     * 建一个可链式 put 的 JSONObject。
     *
     * 返回的是子类，把 put 的受检异常吞掉 —— Android 的 JSONObject.put 只会因为
     * key 为 null 或值类型不支持而抛，这里 key 全是字面量、值全是基本类型，
     * 实际不会发生。
     */
    private static SafeJson json() { return new SafeJson(); }

    static final class SafeJson extends JSONObject {
        @Override
        public JSONObject put(String name, boolean value) {
            try { return super.put(name, value); } catch (JSONException e) { return this; }
        }

        @Override
        public JSONObject put(String name, double value) {
            try { return super.put(name, value); } catch (JSONException e) { return this; }
        }

        @Override
        public JSONObject put(String name, int value) {
            try { return super.put(name, value); } catch (JSONException e) { return this; }
        }

        @Override
        public JSONObject put(String name, long value) {
            try { return super.put(name, value); } catch (JSONException e) { return this; }
        }

        @Override
        public JSONObject put(String name, Object value) {
            try { return super.put(name, value); } catch (JSONException e) { return this; }
        }
    }
}
