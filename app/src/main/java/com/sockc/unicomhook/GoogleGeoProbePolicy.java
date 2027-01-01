package com.sockc.unicomhook;

import java.util.Arrays;
import java.util.Map;

/** Counts only fixed endpoint categories. No marker arguments or location data. */
final class GoogleGeoProbePolicy {
    static final long WINDOW_MS=120_000L;
    static final int MAX_COUNT=200;
    static boolean allowed(String stage,String code){
        if(GoogleGeoPolicy.IN.equals(stage))return Arrays.asList("MAPS_GEO_COLD","MAPS_GEO_WARM").contains(code);
        if(!GoogleGeoPolicy.OUT.equals(stage))return false;
        return Arrays.asList("HUB_ACTIVITY_ENTER","SDK_GOOGLEMAP_PRESENT","SDK_MARKER_PRESENT","SDK_MAPVIEW_PRESENT",
                "SDK_GOOGLEMAP_UNAVAILABLE","SDK_MARKER_UNAVAILABLE","SDK_MAPVIEW_UNAVAILABLE",
                "SDK_ADD_MARKER_HOOK","SDK_SET_POSITION_HOOK","SDK_ADD_CIRCLE_HOOK","SDK_MAP_ASYNC_REQUEST_HOOK",
                "SDK_ADD_MARKER","SDK_SET_POSITION","SDK_ADD_CIRCLE","SDK_MAP_ASYNC_REQUEST",
                "GEO_EXPLICIT_MAPS","GEO_RESOLVED_MAPS","NON_GEO_EXPLICIT_MAPS","GEO_OTHER_OR_UNRESOLVED",
                "OUT_INSTRUMENTATION","OUT_ACTIVITY","OUT_CONTEXT").contains(code);
    }
    static String endpoint(String e){
        if(e==null)return null;
        if(e.startsWith("Instrumentation."))return "OUT_INSTRUMENTATION";
        if(e.startsWith("Activity."))return "OUT_ACTIVITY";
        if(e.startsWith("ContextWrapper.")||e.startsWith("ContextImpl."))return "OUT_CONTEXT";
        return null;
    }
    static void count(Map<String,Integer> counts,String code){
        int old=counts.containsKey(code)?counts.get(code):0;
        if(old<MAX_COUNT)counts.put(code,old+1);
    }
}
