package io.mo.xiaoaiplug.amap;

import org.json.JSONObject;

/**
 * 高德语音命令构造 —— 命令名取自 DataAPI 枚举，参数按对应 Model 的 @JsonFieldAnnotation 填。
 */
public final class AmapCommands {

    private AmapCommands() {}

    // ---- 命令名（DataAPI 枚举里的 getMethod() 返回值）----
    public static final String SEARCH_POI_INFO = "searchPoiInfo";
    public static final String SELECT_POI = "selectPoi";
    public static final String REQUEST_ROUTE = "requestRoute";
    public static final String EXIT_NAVI = "exitNavi";
    public static final String GET_NAVI_STATUS = "getNaviStatus";
    public static final String GET_CURRENT_LOCATION_INFO = "getCurrentLocationInfo";

    /**
     * 搜索 POI。
     *
     * 对应 VoiceQueryModel：`@JsonFieldAnnotation(jsonFieldKey = "keyword") public String keyword;`
     */
    public static JSONObject searchPoi(String keyword) {
        JSONObject o = new JSONObject();
        try {
            o.put("keyword", keyword);
        } catch (Throwable ignored) { }
        return o;
    }

    /**
     * 选中第 N 个候选。
     *
     * 对应 PoiSelector：
     *   type  —— 0=起点 1=途经 2=终点 3=其他
     *   index —— 从 1 开始的序号
     *   loopIndex
     */
    public static JSONObject selectPoi(int type, int index) {
        JSONObject o = new JSONObject();
        try {
            o.put("type", type);
            o.put("index", index);
            o.put("loopIndex", 0);
        } catch (Throwable ignored) { }
        return o;
    }

    /** 终点类型常量（PoiSelector.POI_TYPE_END）。 */
    public static final int POI_TYPE_END = 2;

    public static JSONObject empty() {
        return new JSONObject();
    }
}
