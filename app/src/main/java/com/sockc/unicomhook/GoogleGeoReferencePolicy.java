package com.sockc.unicomhook;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Pure, deliberately conservative own-device GNSS quality and time matching policy. */
final class GoogleGeoReferencePolicy {
    static final long WINDOW_MS=30_000L, MAX_AGE_MS=5_000L, MAX_MATCH_MS=75_000L;
    static final int MIN_COUNT=3, MAX_COUNT=32;
    static final class Fix {
        final GoogleGeoPolicy.Point point; final long time; final double accuracy;
        Fix(GoogleGeoPolicy.Point point,long time,double accuracy){this.point=point;this.time=time;this.accuracy=accuracy;}
    }
    static Fix accept(GoogleGeoPolicy.Point p,long time,long received,long started,double accuracy,boolean mock,boolean gps){
        if(p==null||mock||!gps||time<started||time>received||received-time>MAX_AGE_MS||
                !Double.isFinite(accuracy)||accuracy<=0||accuracy>30)return null;
        return new Fix(p,time,accuracy);
    }
    static final class Sample {
        final Fix representative;final int count;final double spread, maxAccuracy;
        final long first,last;
        Sample(Fix representative,int count,double spread,double maxAccuracy,long first,long last){
            this.representative=representative;this.count=count;this.spread=spread;
            this.maxAccuracy=maxAccuracy;this.first=first;this.last=last;
        }
    }
    static Sample summarize(List<Fix> items){
        if(items==null||items.size()<MIN_COUNT||items.size()>MAX_COUNT)return null;
        List<Fix> sorted=new ArrayList<>(items);
        sorted.sort((a,b)->Long.compare(a.time,b.time));
        long first=sorted.get(0).time,last=sorted.get(sorted.size()-1).time;
        if(last-first<2000||last-first>WINDOW_MS)return null;
        double spread=0,maxAccuracy=0,best=Double.POSITIVE_INFINITY;
        Fix center=null;
        for(int i=0;i<sorted.size();i++){
            Fix x=sorted.get(i);
            if(i>0&&x.time==sorted.get(i-1).time)return null;
            maxAccuracy=Math.max(maxAccuracy,x.accuracy);
            double total=0;
            for(Fix y:sorted){double d=GoogleGeoPolicy.distance(x.point,y.point);spread=Math.max(spread,d);total+=d;}
            if(total<best){center=x;best=total;}
        }
        if(spread>35||center==null)return null;
        return new Sample(center,sorted.size(),spread,maxAccuracy,first,last);
    }
    static final class Match {
        final Sample before,after,nearest;
        final boolean bracketed;final double drift;
        Match(Sample before,Sample after,Sample nearest,boolean bracketed,double drift){
            this.before=before;this.after=after;this.nearest=nearest;this.bracketed=bracketed;this.drift=drift;
        }
    }
    static Match match(List<Sample> samples,long event){
        Sample before=null,after=null,nearest=null;long distance=Long.MAX_VALUE;
        for(Sample s:samples){
            long delta=Math.abs(s.representative.time-event);
            if(delta>MAX_MATCH_MS)continue;
            if(delta<distance){nearest=s;distance=delta;}
            if(s.last<=event&&(before==null||s.last>before.last))before=s;
            if(s.first>=event&&(after==null||s.first<after.first))after=s;
        }
        double drift=before!=null&&after!=null?GoogleGeoPolicy.distance(before.representative.point,after.representative.point):Double.NaN;
        boolean bracketed=Double.isFinite(drift)&&drift<=35;
        return new Match(before,after,nearest,bracketed,drift);
    }
    static String quality(Sample s){
        return String.format(Locale.US,"%d 个有效 GPS 点；最大精度半径 %.1f m；组内最大距离 %.1f m",s.count,s.maxAccuracy,s.spread);
    }
    static String timing(Sample s,long event){return String.format(Locale.US,"%+.1f 秒", (s.representative.time-event)/1000.0);}
}
