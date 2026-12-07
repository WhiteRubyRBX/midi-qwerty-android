package com.whiteruby.midiqwerty.ipc;

interface IKeyInjectorService {
    boolean injectCharacter(String character, long eventTime);
    void releaseAll();
    int getProcessUid();
}
