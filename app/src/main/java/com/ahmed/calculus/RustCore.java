package com.ahmed.calculus;

public class RustCore {
    static {
        System.loadLibrary("calc_core");
    }

    public static native String eval(String op, String payloadJson);
}
