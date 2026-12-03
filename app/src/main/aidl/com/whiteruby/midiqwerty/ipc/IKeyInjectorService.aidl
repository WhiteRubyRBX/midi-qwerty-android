package com.whiteruby.midiqwerty.ipc;

interface IKeyInjectorService {
    boolean injectKey(int keyCode, boolean down, int metaState, long eventTime);
    void releaseAll();
    int getProcessUid();
}
