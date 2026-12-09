package com.sockc.unicomhook;

/** Only undo our own VISIBLE -> GONE mutation. External writes revoke ownership. */
final class AdVisibilityLease {
    static final int VISIBLE=0,GONE=8;
    private boolean owned;
    synchronized boolean begin(int visibility){
        if(owned||visibility!=VISIBLE)return false;
        owned=true;return true;
    }
    synchronized void complete(int visibility){if(visibility!=GONE)owned=false;}
    synchronized void externalWrite(){owned=false;}
    synchronized boolean owns(int visibility){return owned&&visibility==GONE;}
    synchronized boolean release(int visibility){
        boolean restore=owns(visibility);owned=false;return restore;
    }
}
