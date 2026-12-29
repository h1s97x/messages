package com.zenkit.messages.domain.model

/** 通话记录条目：用于联系人选择器的「通话」页。 */
data class CallLogItem(
    val number: String,
    val name: String? = null,
    val date: Long,
    val count: Int = 1,
)

/** 联系人群组及其成员号码：用于联系人选择器的「群组」页。 */
data class ContactGroupItem(
    val id: Long,
    val title: String,
    val numbers: List<String>,
)
