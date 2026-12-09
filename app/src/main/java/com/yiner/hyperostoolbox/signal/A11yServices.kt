package com.yiner.hyperostoolbox.signal

/** enabled_accessibility_services 的增删，只动自己这一项。纯函数，便于单元测试。 */
object A11yServices {
    fun parts(value: String?): List<String> =
        value.orEmpty().split(':').map { it.trim() }.filter { it.isNotEmpty() }

    fun contains(value: String?, component: String, shortComponent: String): Boolean =
        parts(value).any { it.equals(component, true) || it.equals(shortComponent, true) }

    fun add(value: String?, component: String, shortComponent: String): String =
        if (contains(value, component, shortComponent)) value.orEmpty() else (parts(value) + component).joinToString(":")

    fun remove(value: String?, component: String, shortComponent: String): String =
        parts(value).filterNot { it.equals(component, true) || it.equals(shortComponent, true) }.joinToString(":")
}
