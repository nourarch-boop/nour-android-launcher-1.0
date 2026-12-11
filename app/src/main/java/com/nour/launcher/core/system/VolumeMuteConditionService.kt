package com.nour.launcher.core.system

import android.content.Context
import android.net.Uri
import android.service.notification.Condition
import android.service.notification.ConditionProviderService

/** The popup creates this rule on mute and removes it on unmute. Android can
 * resubscribe after the launcher process exits without losing the user's choice. */
class VolumeMuteConditionService : ConditionProviderService() {
    override fun onConnected() = Unit

    override fun onSubscribe(conditionId: Uri) {
        if (conditionId == id(this)) notifyCondition(activeCondition(conditionId))
    }

    override fun onUnsubscribe(conditionId: Uri) = Unit

    companion object {
        internal fun id(context: Context): Uri =
            Condition.newId(context).appendPath("volume-popup-mute").build()

        internal fun activeCondition(id: Uri) =
            Condition(id, "Mute all sounds", Condition.STATE_TRUE)
    }
}
