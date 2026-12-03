package com.example.shizuku;

interface IPhoneMicRoutingService {
    // Shizuku UserService destroy transaction ID is fixed at 16777114
    void destroy() = 16777114;

    boolean ping() = 1;
    boolean enforceBuiltInMic(int outputType, String bluetoothAddress, boolean isMisdetectedHeadset) = 2;
    boolean restoreDefaultRouting() = 3;
    boolean isHfpSuppressed() = 4;
}
