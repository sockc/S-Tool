package com.sockc.unicomhook;

import java.net.URLDecoder;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parses only user-initiated geo targets. Names, query text and extras are never retained. */
final class GoogleGeoPolicy {
    static final String HUB = "com.google.android.apps.adm";
    static final String MAPS = "com.google.android.apps.maps";
    static final String OUT = "HUB_OUT", IN = "MAPS_IN";
    private static final String NUMBER = "[+-]?(?:\\d+(?:\\.\\d+)?|\\.\\d+)";
    private static final Pattern PAIR = Pattern.compile("^\\s*("+NUMBER+")\\s*,\\s*("+NUMBER+")\\s*(?:\\([^\\r\\n]*\\))?\\s*$");
    static boolean target(String pkg) { return HUB.equals(pkg) || MAPS.equals(pkg); }
    static boolean targetProcess(String pkg,String process){return target(pkg)&&process!=null&&(pkg.equals(process)||process.startsWith(pkg+":"));}
    static boolean stageAllowed(String pkg,String stage) {
        return HUB.equals(pkg)&&OUT.equals(stage)||MAPS.equals(pkg)&&IN.equals(stage);
    }
    static final class Point {
        final double lat,lon;
        Point(double lat,double lon){this.lat=lat;this.lon=lon;}
        String format(){return String.format(Locale.US,"%.6f, %.6f",lat,lon);}
    }
    static Point point(double lat,double lon) {
        return Double.isFinite(lat)&&Double.isFinite(lon)&&Math.abs(lat)<=90&&Math.abs(lon)<=180
                ?new Point(lat,lon):null;
    }
    static Point pair(String text) {
        if(text==null||text.length()>1024)return null;
        Matcher m=PAIR.matcher(text);
        if(!m.matches())return null;
        try{return point(Double.parseDouble(m.group(1)),Double.parseDouble(m.group(2)));}
        catch(NumberFormatException ignored){return null;}
    }
    static final class Target {
        final String format; final Point point;
        Target(String format,Point point){this.format=format;this.point=point;}
    }
    private static String decode(String s){
        try{return URLDecoder.decode(s,"UTF-8");}catch(Exception ignored){return "";}
    }
    static Target parse(String uri){
        if(uri==null||uri.length()>4096||!uri.regionMatches(true,0,"geo:",0,4))return new Target("unsupported",null);
        String[] parts=uri.substring(4).split("\\?",2);
        Point anchor=pair(decode(parts[0]));
        if(parts.length==2){
            boolean query=false;
            Point match=null;
            for(String field:parts[1].split("&")){
                int eq=field.indexOf('=');
                if(eq<0||!"q".equals(decode(field.substring(0,eq))))continue;
                if(query)return new Target("ambiguous_q",null);
                query=true;match=pair(decode(field.substring(eq+1)));
            }
            if(query)return new Target(match==null?"text_or_unknown_q":"geo_q",match);
        }
        if(anchor!=null&&anchor.lat==0&&anchor.lon==0)return new Target("zero_anchor",null);
        return new Target(anchor==null?"unknown_geo":"geo_anchor",anchor);
    }
    // Empirical GCJ approximation for comparative diagnostics only. Bounding box is
    // not a legal/geographic boundary; never use it as an automatic apply decision.
    static boolean candidateRegion(Point p){
        return p!=null&&p.lat>=18.0&&p.lat<=54.0&&p.lon>=73.0&&p.lon<=135.1;
    }
    private static double latTerm(double x,double y){
        double v=-100+2*x+3*y+0.2*y*y+0.1*x*y+0.2*Math.sqrt(Math.abs(x));
        v+=(20*Math.sin(6*x*Math.PI)+20*Math.sin(2*x*Math.PI))*2/3;
        v+=(20*Math.sin(y*Math.PI)+40*Math.sin(y*Math.PI/3))*2/3;
        return v+(160*Math.sin(y*Math.PI/12)+320*Math.sin(y*Math.PI/30))*2/3;
    }
    private static double lonTerm(double x,double y){
        double v=300+x+2*y+0.1*x*x+0.1*x*y+0.1*Math.sqrt(Math.abs(x));
        v+=(20*Math.sin(6*x*Math.PI)+20*Math.sin(2*x*Math.PI))*2/3;
        v+=(20*Math.sin(x*Math.PI)+40*Math.sin(x*Math.PI/3))*2/3;
        return v+(150*Math.sin(x*Math.PI/12)+300*Math.sin(x*Math.PI/30))*2/3;
    }
    static Point forward(Point p){
        if(!candidateRegion(p))return null;
        double rad=Math.toRadians(p.lat), sin=Math.sin(rad);
        double magic=1-0.006693421622965943*sin*sin, sqrt=Math.sqrt(magic);
        double a=6378245.0;
        double dlat=Math.toDegrees(latTerm(p.lon-105,p.lat-35)*magic*sqrt/(a*(1-0.006693421622965943)));
        double dlon=Math.toDegrees(lonTerm(p.lon-105,p.lat-35)*sqrt/(a*Math.cos(rad)));
        return point(p.lat+dlat,p.lon+dlon);
    }
    static Point reverse(Point p){
        if(!candidateRegion(p))return null;
        Point estimate=p;
        for(int i=0;i<16;i++){
            Point predicted=forward(estimate);
            if(predicted==null)return null;
            if(distance(predicted,p)<0.02)return estimate;
            estimate=point(estimate.lat+p.lat-predicted.lat,estimate.lon+p.lon-predicted.lon);
            if(estimate==null)return null;
        }
        return null;
    }
    static String best(Point raw,Point ref){
        if(raw==null||ref==null)return "无参考点";
        Point f=forward(raw),r=reverse(raw);
        double d=distance(ref,raw), df=f==null?Double.POSITIVE_INFINITY:distance(ref,f), dr=r==null?Double.POSITIVE_INFINITY:distance(ref,r);
        double min=Math.min(d,Math.min(df,dr));
        if((d-min<10&&df-min<10)||(d-min<10&&dr-min<10)||(df-min<10&&dr-min<10))return "候选接近，无法区分";
        return min==d?"保持原值":min==df?"WGS→GCJ":"GCJ→WGS";
    }
    static String previewUri(Point p){
        return p==null?null:String.format(Locale.US,"geo:0,0?q=%.7f,%.7f",p.lat,p.lon);
    }
    static String centerUri(Point p){
        return p==null?null:String.format(Locale.US,"geo:%.7f,%.7f?z=20",p.lat,p.lon);
    }
    static double distance(Point a,Point b){
        double dlat=Math.toRadians(b.lat-a.lat),dlon=Math.toRadians(b.lon-a.lon);
        double h=Math.sin(dlat/2)*Math.sin(dlat/2)+Math.cos(Math.toRadians(a.lat))*Math.cos(Math.toRadians(b.lat))*Math.sin(dlon/2)*Math.sin(dlon/2);
        return 6371008.8*2*Math.asin(Math.sqrt(Math.min(1,Math.max(0,h))));
    }
    static String delta(Point a,Point b){
        double north=(b.lat-a.lat)*111195.08;
        double east=(b.lon-a.lon)*111195.08*Math.cos(Math.toRadians((a.lat+b.lat)/2));
        return String.format(Locale.US,"距离 %.1f m；东向 %+.1f m；北向 %+.1f m",distance(a,b),east,north);
    }
}
