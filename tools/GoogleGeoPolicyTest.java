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
        System.out.println("PASS Google geo RC2 parser, scope, ambiguity, distance, conversion round-trip and preview");
    }
}
