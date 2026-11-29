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
 * 注意：Android 的 `JSONObject.put()` 声明抛 `JSONException`（受检异常），
 * 所以每个方法内部都要 try/catch。这里不用链式 put —— 链式会让返回类型退化成
 * `JSONObject`，异常检查重新出现，反而不如平铺清楚。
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
        JSONObject o = new JSONObject();
        try {
            o.put("keyword", keyword);
        } catch (JSONException ignored) {
        }
        return o;
    }

    public static JSONObject searchTurnPage(int page) {
        JSONObject o = new JSONObject();
        try {
            o.put("page", page);
        } catch (JSONException ignored) {
        }
        return o;
    }

    /**
     * 选中第 N 个候选。
     *
     * 对应 PoiSelector：type（0起/1途/2终/3其他）、index（从 1 开始）、loopIndex。
     */
    public static JSONObject selectPoi(int type, int index, int loopIndex) {
        JSONObject o = new JSONObject();
        try {
            o.put("type", type);
            o.put("index", index);
            o.put("loopIndex", loopIndex);
        } catch (JSONException ignored) {
        }
        return o;
    }

    public static JSONObject requestRoute(int requestMode, String params) {
        JSONObject o = new JSONObject();
        try {
            o.put("requestMode", requestMode);
            if (params != null && !params.isEmpty()) {
                o.put("params", params);
            }
        } catch (JSONException ignored) {
        }
        return o;
    }

    public static JSONObject exitNavi() { return new JSONObject(); }

    public static JSONObject getNaviStatus() { return new JSONObject(); }

    public static JSONObject getCurrentLocation() { return new JSONObject(); }

    public static JSONObject mute(boolean on) {
        JSONObject o = new JSONObject();
        try {
            o.put("mute", on ? 1 : 0);
        } catch (JSONException ignored) {
        }
        return o;
    }

    public static JSONObject adjustVolume(int delta) {
        JSONObject o = new JSONObject();
        try {
            o.put("volume", delta);
        } catch (JSONException ignored) {
        }
        return o;
    }

    public static JSONObject previewMap(boolean on) {
        JSONObject o = new JSONObject();
        try {
            o.put("preview", on ? 1 : 0);
        } catch (JSONException ignored) {
        }
        return o;
    }

    public static JSONObject setTraffic(boolean on) {
        JSONObject o = new JSONObject();
        try {
            o.put("traffic", on ? 1 : 0);
        } catch (JSONException ignored) {
        }
        return o;
    }

    public static JSONObject empty() { return new JSONObject(); }
}
