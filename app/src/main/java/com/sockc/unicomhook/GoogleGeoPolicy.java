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
