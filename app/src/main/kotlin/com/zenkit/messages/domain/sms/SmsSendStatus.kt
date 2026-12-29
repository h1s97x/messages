package com.zenkit.messages.domain.sms

/** 发送回执状态（由 Android 层把 `SmsManager.RESULT_*` 常量映射进来，保持领域层纯 Kotlin）。 */
enum class SmsSendStatus {
    SENT,
    NO_SERVICE,
    RADIO_OFF,
    NULL_PDU,
    LIMIT_EXCEEDED,
    FDN_CHECK_FAILURE,
    SHORT_CODE_NOT_ALLOWED,
    GENERIC_FAILURE,
    ;

    val failed: Boolean get() = this != SENT

    /** 失败时可直接展示的中文原因；成功返回 null。 */
    fun failureReason(): String? = when (this) {
        SENT -> null
        NO_SERVICE -> "无移动网络信号"
        RADIO_OFF -> "飞行模式或无线电已关闭"
        NULL_PDU -> "短信内容为空"
        LIMIT_EXCEEDED -> "短信发送条数超出限制"
        FDN_CHECK_FAILURE -> "固定拨号限制，无法发送"
        SHORT_CODE_NOT_ALLOWED -> "短代码发送被拒绝"
        GENERIC_FAILURE -> "运营商或网络暂时不可用"
    }

    companion object {
        /**
         * 映射 `SmsManager.RESULT_*` 数值：
         * -1 = OK，1 = GENERIC_FAILURE，2 = RADIO_OFF，3 = NULL_PDU，
         * 4 = NO_SERVICE，5 = LIMIT_EXCEEDED，6 = FDN_CHECK_FAILURE，
         * 7 = SHORT_CODE_NOT_ALLOWED，8 = SHORT_CODE_NEVER_ALLOWED。
         */
        fun fromResultCode(code: Int): SmsSendStatus = when (code) {
            -1 -> SENT
            2 -> RADIO_OFF
            3 -> NULL_PDU
            4 -> NO_SERVICE
            5 -> LIMIT_EXCEEDED
            6 -> FDN_CHECK_FAILURE
            7, 8 -> SHORT_CODE_NOT_ALLOWED
            else -> GENERIC_FAILURE
        }
    }
}
