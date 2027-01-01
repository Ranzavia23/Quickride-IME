package com.quickride.ime.ime

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.inputmethod.InputMethodManager

data class ImeActivationStatus(
    val isEnabled: Boolean,
    val isSelected: Boolean,
)

object ImeStatusChecker {

    fun checkStatus(context: Context): ImeActivationStatus {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        val enabledIds = imm?.enabledInputMethodList?.map { it.id }.orEmpty()
        val defaultImeId = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.DEFAULT_INPUT_METHOD,
        )
        return resolveStatus(
            packageName = context.packageName,
            serviceClassName = QuickChatImeService::class.java.name,
            enabledInputMethodIds = enabledIds,
            defaultInputMethodId = defaultImeId,
        )
    }

    internal fun resolveStatus(
        packageName: String,
        serviceClassName: String,
        enabledInputMethodIds: List<String>,
        defaultInputMethodId: String?,
    ): ImeActivationStatus {
        val targetComponent = ComponentName(packageName, serviceClassName)
        val isEnabled = enabledInputMethodIds.any { matchesComponent(it, targetComponent) }
        val isSelected = defaultInputMethodId != null &&
            matchesComponent(defaultInputMethodId, targetComponent)
        return ImeActivationStatus(
            isEnabled = isEnabled,
            isSelected = isSelected,
        )
    }

    private fun matchesComponent(rawId: String, target: ComponentName): Boolean {
        val parsed = ComponentName.unflattenFromString(rawId)
        if (parsed != null) {
            return parsed.packageName == target.packageName && parsed.className == target.className
        }
        return rawId == target.flattenToShortString() || rawId == target.flattenToString()
    }
}
