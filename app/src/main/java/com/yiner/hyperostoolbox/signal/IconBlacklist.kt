package com.yiner.hyperostoolbox.signal

/** icon_blacklist 的增删。纯函数，便于单元测试。 */
object IconBlacklist {
    const val KEY = "icon_blacklist"
    const val MOBILE = "mobile"

    fun tokens(value: String?): List<String> =
        value.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }

    fun hidesMobile(value: String?): Boolean = MOBILE in tokens(value)

    /** 在原值后面加上 mobile；已经有了就原样返回。 */
    fun withMobile(value: String?): String {
        val t = tokens(value)
        return if (MOBILE in t) t.joinToString(",") else (t + MOBILE).joinToString(",")
    }

    /** 去掉 mobile，其它项保持原顺序。 */
    fun withoutMobile(value: String?): String = tokens(value).filter { it != MOBILE }.joinToString(",")
}
