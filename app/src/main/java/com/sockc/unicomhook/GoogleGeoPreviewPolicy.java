package com.sockc.unicomhook;

/** RC6: compare an explicitly selected, bounded snapshot; no GPS or caller assumption. */
final class GoogleGeoPreviewPolicy {
    static final long FRESH_MS=180_000L,COMPARE_MS=300_000L;
    static final long QUICK_CAPTURE_MS=90_000L,QUICK_RETAIN_MS=210_000L,QUICK_POINT_MS=120_000L;
    static boolean eligible(String stage,String format,GoogleGeoPolicy.Point point,long time,long now,long lockedUntil){
        return GoogleGeoPolicy.IN.equals(stage)&&"geo_q".equals(format)&&point!=null&&time<=now&&
            GoogleGeoPolicy.forward(point)!=null&&(lockedUntil>0?now<lockedUntil:now-time<=FRESH_MS);
    }
    static String query(GoogleGeoPolicy.Point raw,int variant,boolean center){
        if(raw==null||variant<0||variant>1)return null;
        GoogleGeoPolicy.Point converted=GoogleGeoPolicy.forward(raw);
        if(converted==null)return null;
        GoogleGeoPolicy.Point p=variant==0?raw:converted;
        return center?GoogleGeoPolicy.centerUri(p):GoogleGeoPolicy.previewUri(p);
    }
    static boolean quickEligible(String stage,String format,GoogleGeoPolicy.Point point,long time,long now){
        return eligible(stage,format,point,time,now,0)&&now-time<=QUICK_POINT_MS;
    }
    static String quickQuery(boolean enabled,boolean confirmed,boolean consumed,boolean sameSession,
                             String stage,String format,GoogleGeoPolicy.Point point,long time,long now,int variant){
        if(!enabled||!confirmed||consumed||!sameSession||!quickEligible(stage,format,point,time,now))return null;
        return query(point,variant,false);
    }
    static boolean complete(int pins,int centers){return (pins&3)==3||(centers&3)==3;}
    static String maskText(int mask){return (mask&3)==3?"A+B":(mask&1)!=0?"A":(mask&2)!=0?"B":"无";}
}
