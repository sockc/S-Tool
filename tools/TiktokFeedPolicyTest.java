package com.sockc.unicomhook;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class TiktokFeedPolicyTest {
    public static final class Commerce {
        public int brandedContentType;
        public int brandOrganicType;
        public boolean isBrandedContent() { return brandedContentType > 0; }
    }
    public static final class RawAd {
        public long getAdId() { return 100L; }
    }
    public static final class Video {
        boolean ad, pseudo, live, photo;
        public boolean _isAd, _isSoftAd;
        public Object raw;
        public Commerce commerce;
        public int products;
        public boolean isAd() { return ad; }
        public boolean isPseudoAd() { return pseudo; }
        public Object getAwemeRawAd() { return raw; }
        public Commerce getCommerceVideoAuthInfo() { return commerce; }
        public int getProductsCount() { return products; }
        public boolean isLive() { return live; }
        public boolean isPhotoMode() { return photo; }
    }
    private static TiktokFeedPolicy policy(boolean a, boolean p, boolean s, boolean l, boolean i) {
        return new TiktokFeedPolicy(Video.class, new TiktokFeedPolicy.Options(a,p,s,l,i));
    }
    private static void check(boolean b) { if (!b) throw new AssertionError(); }
    public static void main(String[] args) {
        Video normal = new Video(), ad = new Video(), raw = new Video(), pseudo = new Video(),
                transport = new Video(), soft = new Video(), paid = new Video(), shop = new Video(),
                live = new Video(), photo = new Video(), blank = new Video();
        ad.ad = true; raw.raw = new RawAd(); pseudo.pseudo = true;
        transport._isAd = true; soft._isSoftAd = true;
        paid.commerce = new Commerce(); paid.commerce.brandedContentType = 8;
        blank.commerce = new Commerce();
        shop.products = 1; live.live = true; photo.photo = true;
        TiktokFeedPolicy a = policy(true,false,false,false,false);
        List<?> clean = Arrays.asList(normal, blank, null, paid, shop, live, photo);
        check(a.filter(clean) == clean);
        check(a.filter(null) == null);
        List<?> input = Collections.unmodifiableList(Arrays.asList(ad, normal, raw, null, pseudo, transport, soft, paid, shop, live, photo));
        check(a.filter(input).equals(Arrays.asList(normal,null,paid,shop,live,photo)));
        check(input.size() == 11);
        List<?> allAds=Arrays.asList(ad, raw);
        check(a.filter(allAds)==allAds);
        Video emptyRaw=new Video(); emptyRaw.raw=new Object();
        check(!a.shouldRemove(emptyRaw));
        check(policy(false,true,false,false,false).filter(input).size() == 10);
        check(policy(false,false,true,false,false).shouldRemove(shop));
        check(!policy(false,false,true,false,false).shouldRemove(paid));
        check(policy(false,false,false,true,false).shouldRemove(live));
        check(policy(false,false,false,false,true).shouldRemove(photo));
        check(!policy(false,false,false,false,true).shouldRemove(live));
        check(policy(true,true,true,true,true).filter(input).equals(Arrays.asList(normal,null)));
        check(!policy(true,true,true,true,true).shouldRemove("Sponsored"));
        check(!policy(true,true,true,true,true).shouldRemove(blank));
        check(policy(false,false,false,false,false).filter(input) == input);
        System.out.println("PASS 16 TikTok feed policy checks");
    }
}
