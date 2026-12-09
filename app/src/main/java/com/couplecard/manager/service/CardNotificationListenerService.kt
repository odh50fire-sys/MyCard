package com.couplecard.manager.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.couplecard.manager.CoupleCardApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class CardNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // 카드사 앱, 토스, 대구로페이(iM샵), 하나머니, 네이버/카카오, 삼성월렛 등 금융 알림 허용 패키지
    private val ignoredPackages = setOf(
        "com.couplecard.manager",
        "com.android.systemui",
        "android"
    )

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val statusNotif = sbn ?: return
        val pkg = statusNotif.packageName.orEmpty()
        if (pkg in ignoredPackages) return

        // 기본 SMS 앱 푸시는 SMS Receiver/Scanner와 겹치므로 제외 가능하나,
        // RCS 채팅 메시지 대비 3분 중복 필터가 안전하게 걸러줌
        val extras = statusNotif.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()

        val body = if (bigText.length > text.length) bigText else text
        val combined = "$title\n$body".trim()
        if (combined.length < 8 || !combined.contains("원")) return

        val app = applicationContext as? CoupleCardApp ?: return
        val postTime = statusNotif.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()

        serviceScope.launch {
            app.repository.ingestIncomingMessage(
                rawText = combined,
                senderOrPackage = pkg,
                timestampMillis = postTime,
                source = "PUSH"
            )
        }
    }
}
