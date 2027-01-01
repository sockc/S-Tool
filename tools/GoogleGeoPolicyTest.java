package com.sockc.unicomhook;
public final class GoogleGeoPolicyTest {
    private static void check(boolean yes){if(!yes)throw new AssertionError();}
    public static void main(String[] args){
        check(GoogleGeoPolicy.stageAllowed(GoogleGeoPolicy.HUB,GoogleGeoPolicy.OUT));
        check(!GoogleGeoPolicy.stageAllowed(GoogleGeoPolicy.MAPS,GoogleGeoPolicy.OUT));
        check(!GoogleGeoPolicy.target("com.google.android.gms"));
        GoogleGeoPolicy.Target t=GoogleGeoPolicy.parse("geo:0,0?q=23.1%2C113.2%28test%29");
        check(t.point!=null&&t.point.lat==23.1&&t.point.lon==113.2&&"geo_q".equals(t.format));
        check(GoogleGeoPolicy.parse("geo:23.1,113.2?z=15").point!=null);
        check(GoogleGeoPolicy.parse("geo:23.1,113.2?q=address").point==null);
        check(GoogleGeoPolicy.parse("geo:0,0").point==null);
        check(GoogleGeoPolicy.parse("geo:0,0?q=23,113&q=24,114").point==null);
        check(GoogleGeoPolicy.parse("geo:91,113").point==null);
        check(GoogleGeoPolicy.parse("https://example.com/?q=23,113").point==null);
        check(GoogleGeoPolicy.parse("geo:0,0?q=%zz").point==null);
        check(GoogleGeoPolicy.distance(GoogleGeoPolicy.point(0,0),GoogleGeoPolicy.point(0,.001))>110);
        check(GoogleGeoPolicy.distance(GoogleGeoPolicy.point(0,0),GoogleGeoPolicy.point(0,.001))<112);
        check(GoogleGeoPolicy.delta(GoogleGeoPolicy.point(23,113),GoogleGeoPolicy.point(23,113)).contains("0.0 m"));
        check(GoogleGeoPolicy.targetProcess(GoogleGeoPolicy.HUB,GoogleGeoPolicy.HUB+":remote"));
        check(!GoogleGeoPolicy.targetProcess(GoogleGeoPolicy.HUB,"other"));
        GoogleGeoPolicy.Point synthetic=GoogleGeoPolicy.point(23.13,113.26);
        GoogleGeoPolicy.Point transformed=GoogleGeoPolicy.forward(synthetic);
        check(transformed!=null&&transformed.lon>synthetic.lon&&transformed.lat<synthetic.lat);
        double fDist=GoogleGeoPolicy.distance(synthetic,transformed);
        check(fDist>500&&fDist<800);
        GoogleGeoPolicy.Point roundTrip=GoogleGeoPolicy.reverse(transformed);
        check(roundTrip!=null&&GoogleGeoPolicy.distance(synthetic,roundTrip)<0.03);
        check("WGS→GCJ".equals(GoogleGeoPolicy.best(synthetic,transformed)));
        check("GCJ→WGS".equals(GoogleGeoPolicy.best(transformed,synthetic)));
        check("保持原值".equals(GoogleGeoPolicy.best(synthetic,synthetic)));
        check(GoogleGeoPolicy.forward(GoogleGeoPolicy.point(1.35,103.82))==null); // clearly outside the mainland diagnostic rectangle
        check(GoogleGeoPolicy.forward(GoogleGeoPolicy.point(51.5,-0.12))==null);
        check(GoogleGeoPolicy.reverse(GoogleGeoPolicy.point(51.5,-0.12))==null);
        check(GoogleGeoPolicy.previewUri(synthetic).equals("geo:0,0?q=23.1300000,113.2600000"));
        check(GoogleGeoPolicy.centerUri(synthetic).equals("geo:23.1300000,113.2600000?z=20"));
        java.util.List<GoogleGeoReferencePolicy.Fix> fixes=new java.util.ArrayList<>();
        for(int k=0;k<3;k++)fixes.add(GoogleGeoReferencePolicy.accept(synthetic,10000+1000*k,10000+1000*k,10000,8,false,true));
        check(GoogleGeoReferencePolicy.accept(synthetic,10000,17000,10000,8,false,true)==null);
        check(GoogleGeoReferencePolicy.accept(synthetic,10000,10000,10000,31,false,true)==null);
        check(GoogleGeoReferencePolicy.accept(synthetic,10000,10000,10000,8,true,true)==null);
        check(GoogleGeoReferencePolicy.accept(synthetic,10000,10000,10000,8,false,false)==null);
        GoogleGeoReferencePolicy.Sample before=GoogleGeoReferencePolicy.summarize(fixes);
        check(before!=null&&before.count==3);
        java.util.List<GoogleGeoReferencePolicy.Fix> later=new java.util.ArrayList<>();
        for(int k=0;k<3;k++)later.add(GoogleGeoReferencePolicy.accept(synthetic,30000+1000*k,30000+1000*k,30000,8,false,true));
        GoogleGeoReferencePolicy.Sample after=GoogleGeoReferencePolicy.summarize(later);
        check(after!=null);
        java.util.List<GoogleGeoReferencePolicy.Sample> samples=java.util.Arrays.asList(before,after);
        check(GoogleGeoReferencePolicy.match(samples,20000).bracketed);
        check(!GoogleGeoReferencePolicy.match(java.util.Arrays.asList(before),20000).bracketed);
        check(GoogleGeoReferencePolicy.match(samples,200000).nearest==null);
        fixes.add(GoogleGeoReferencePolicy.accept(GoogleGeoPolicy.point(23.15,113.26),15000,15000,10000,8,false,true));
        check(GoogleGeoReferencePolicy.summarize(fixes)==null);
        System.out.println("PASS Google geo RC3 conversion, preview, GPS freshness, quality, stationary and time pairing");
    }
}
