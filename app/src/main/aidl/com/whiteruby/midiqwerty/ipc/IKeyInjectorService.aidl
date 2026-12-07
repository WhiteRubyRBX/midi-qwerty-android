package com.whiteruby.midiqwerty.ipc;

interface IKeyInjectorService {
    boolean injectKey(int keyCode, boolean down, int metaState, long eventTime, int targetUid);
    void releaseAll(int targetUid);
    String runUinputDiagnostics();
    int getProcessUid();
}
