package com.ahmed.calculus

object RustCore {
    init {
        System.loadLibrary("calc_core")
    }

    external fun eval(op: String, payloadJson: String): String

    external fun evalBinary(op: String, payloadJson: String): ByteArray

    external fun evalScalar(
        expr: String,
        angleMode: String,
        notation: String,
        precision: Int,
    ): String
}
