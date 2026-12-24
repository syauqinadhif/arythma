package com.arythma.mobile.notify

import androidx.annotation.StringRes
import com.arythma.mobile.R
import com.arythma.mobile.inference.EcgClass
import com.arythma.mobile.transport.CommandResult

/** What one phone notification says and which screen it opens. */
data class Alert(val tag: String, @StringRes val title: Int, @StringRes val body: Int, val route: String) {
    companion object {
        fun ecgRequested(episodeId: Long, sent: CommandResult) = Alert(
            tag = "episode-$episodeId",
            title = R.string.alert_request_title,
            body = if (sent ==
                CommandResult.SENT
            ) {
                R.string.alert_request_body
            } else {
                R.string.alert_request_body_no_watch
            },
            route = "episode/$episodeId"
        )

        fun ecgMissing(episodeId: Long) = Alert(
            tag = "episode-$episodeId",
            title = R.string.alert_missing_title,
            body = R.string.alert_missing_body,
            route = "episode/$episodeId"
        )

        fun ecgResult(recordingId: String, ecgClass: EcgClass) = Alert(
            tag = "ecg-$recordingId",
            title = when (ecgClass) {
                EcgClass.NORMAL -> R.string.alert_result_normal_title
                EcgClass.AF -> R.string.alert_result_af_title
                EcgClass.OTHER -> R.string.alert_result_other_title
                EcgClass.NOISY -> R.string.alert_result_noisy_title
            },
            body = when (ecgClass) {
                EcgClass.NORMAL -> R.string.alert_result_normal_body
                EcgClass.AF, EcgClass.OTHER -> R.string.alert_result_doctor_body
                EcgClass.NOISY -> R.string.alert_result_noisy_body
            },
            route = "ecg/$recordingId"
        )
    }
}
