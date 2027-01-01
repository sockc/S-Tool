package com.sockc.unicomhook;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.regex.Matcher;

/** RC4 experiment: numeric geo VIEW only, own-device GPS corroboration, one-shot. */
final class GoogleGeoCorrectionPolicy {
    static final long ARM_MS=60_000L;
    private static final String N="[+-]?(?:\\d+(?:\\.\\d+)?|\\.\\d+)";
    private static final Pattern Q=Pattern.compile("^\\s*("+N+")\\s*,\\s*("+N+")\\s*(\\([^\\r\\n]*\\))?\\s*$");
    private static final Pattern Z=Pattern.compile("\\d{1,2}");
    static final class Rewrite {
        final String uri; final GoogleGeoPolicy.Point original, corrected;
        Rewrite(String uri,GoogleGeoPolicy.Point original,GoogleGeoPolicy.Point corrected){
            this.uri=uri;this.original=original;this.corrected=corrected;
        }
    }
    static boolean eligible(GoogleGeoPolicy.Point raw,GoogleGeoPolicy.Point gps){
        if(raw==null||gps==null||GoogleGeoPolicy.distance(raw,gps)>50)return false;
        GoogleGeoPolicy.Point converted=GoogleGeoPolicy.forward(raw), ref=GoogleGeoPolicy.forward(gps);
        if(converted==null||ref==null)return false;
        return GoogleGeoPolicy.distance(raw,ref)>=200&&GoogleGeoPolicy.distance(converted,ref)<=55;
    }
    static boolean authorize(String armedStage,String stage,long now,long deadline,boolean sourceVerified,
                             GoogleGeoPolicy.Point raw,GoogleGeoPolicy.Point ownGps){
        return deadline>now&&sourceVerified&&armedStage!=null&&armedStage.equals(stage)&&
                (GoogleGeoPolicy.OUT.equals(stage)||GoogleGeoPolicy.IN.equals(stage))&&eligible(raw,ownGps);
    }
    private static String dec(String s)throws Exception{return URLDecoder.decode(s,"UTF-8");}
    private static String enc(String s)throws Exception{return URLEncoder.encode(s,"UTF-8");}
    private static String pair(GoogleGeoPolicy.Point p){return String.format(Locale.US,"%.7f,%.7f",p.lat,p.lon);}
    static Rewrite rewrite(String uri){
        if(uri==null||uri.length()>4096||!uri.startsWith("geo:")||uri.indexOf('#')>=0)return null;
        try{
            String[] parts=uri.substring(4).split("\\?",-1);
            if(parts.length!=2)return null; // only the device-tested geo_q form
            String anchorText=dec(parts[0]);
            Matcher anchorMatch=Q.matcher(anchorText);
            if(!anchorMatch.matches()||anchorMatch.group(3)!=null)return null;
            GoogleGeoPolicy.Point anchor=GoogleGeoPolicy.pair(anchorText);
            if(anchor==null)return null;
            String[] fields=parts[1].split("&",-1);
            int qIndex=-1;boolean zoomSeen=false;
            GoogleGeoPolicy.Point raw=null;String label="";
            for(int i=0;i<fields.length;i++){
                int eq=fields[i].indexOf('=');
                if(eq<0)return null;
                String key=dec(fields[i].substring(0,eq)),value=dec(fields[i].substring(eq+1));
                if("q".equals(key)){
                    if(qIndex!=-1)return null;
                    Matcher m=Q.matcher(value);
                    if(!m.matches())return null;
                    raw=GoogleGeoPolicy.pair(value);
                    if(raw==null)return null;
                    label=m.group(3)==null?"":m.group(3);qIndex=i;
                }else if("z".equals(key)){
                    if(zoomSeen||!Z.matcher(value).matches()||Integer.parseInt(value)>23)return null;
                    zoomSeen=true;
                }else return null;
            }
            if(qIndex<0||raw==null)return null;
            boolean zeroAnchor=anchor.lat==0&&anchor.lon==0;
            if(!zeroAnchor&&GoogleGeoPolicy.distance(anchor,raw)>0.2)return null;
            GoogleGeoPolicy.Point fixed=GoogleGeoPolicy.forward(raw);
            if(fixed==null||GoogleGeoPolicy.distance(raw,fixed)<200)return null;
            fields[qIndex]="q="+enc(pair(fixed)+label);
            String result="geo:"+(zeroAnchor?parts[0]:pair(fixed))+"?"+String.join("&",fields);
            GoogleGeoPolicy.Target check=GoogleGeoPolicy.parse(result);
            if(check.point==null||GoogleGeoPolicy.distance(check.point,fixed)>0.05)return null;
            return new Rewrite(result,raw,fixed);
        }catch(Exception ignored){return null;}
    }
}
