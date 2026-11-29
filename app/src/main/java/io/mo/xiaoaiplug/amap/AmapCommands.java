package io.mo.xiaoaiplug.amap;

import org.json.JSONObject;

/**
 * 高德语音命令构造。
 *
 * 命令名取自 `DataAPI` 枚举的 `getMethod()`，参数按对应 Model 的
 * `@JsonFieldAnnotation(jsonFieldKey=...)` 填。
 *
 * 全部信息来自 Jovi 语音 14.8.9.15 内嵌 SDK 的反编译结果。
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

    /**
     * 搜索 POI。
     *
     * 对应 VoiceQueryModel：`@JsonField("keyword") String keyword`
     */
    public static JSONObject searchPoi(String keyword) {
        return json().put("keyword", keyword);
    }

    /** 搜索结果翻页。 */
    public static JSONObject searchTurnPage(int page) {
        return json().put("page", page);
    }

    /**
     * 选中第 N 个候选。
     *
     * 对应 PoiSelector：
     *   type      —— 0=起点 1=途经 2=终点 3=其他
     *   index     —— 从 1 开始的序号
     *   loopIndex —— 循环索引，一般 0
     */
    public static JSONObject selectPoi(int type, int index, int loopIndex) {
        return json()
                .put("type", type)
                .put("index", index)
                .put("loopIndex", loopIndex);
    }

    /** 发起算路（选中 POI 之后调）。 */
    public static JSONObject requestRoute(int requestMode, String params) {
        JSONObject o = json().put("requestMode", requestMode);
        if (params != null && !params.isEmpty()) o.put("params", params);
        return o;
    }

    /** 退出导航。 */
    public static JSONObject exitNavi() {
        return json();
    }

    /** 导航状态查询。 */
    public static JSONObject getNaviStatus() {
        return json();
    }

    /** 当前位置。 */
    public static JSONObject getCurrentLocation() {
        return json();
    }

    /** 静音开关。 */
    public static JSONObject mute(boolean on) {
        return json().put("mute", on ? 1 : 0);
    }

    /** 调音量。 */
    public static JSONObject adjustVolume(int delta) {
        return json().put("volume", delta);
    }

    /** 预览地图开关。 */
    public static JSONObject previewMap(boolean on) {
        return json().put("preview", on ? 1 : 0);
    }

    /** 路况开关。 */
    public static JSONObject setTraffic(boolean on) {
        return json().put("traffic", on ? 1 : 0);
    }

    /** 空参数（无参命令用）。 */
    public static JSONObject empty() {
        return json();
    }

    private static JSONObject json() {
        return new JSONObject();
    }
}
