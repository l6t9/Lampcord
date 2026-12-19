package me.lampu.lampcord

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import me.lampu.lampcord.shared.notifications.MessageNotifier
import me.lampu.lampcord.shared.notifications.PushTokenRegistrar
import me.lampu.lampcord.shared.state.SessionManager
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val androidNotificationModule = module {
    single<MessageNotifier> {
        AndroidMessageNotifier(
            context = androidContext(),
            notificationStore = get(),
            userStore = get(),
            tokenStore = get(),
            activeAccountIdProvider = { runCatching { get<SessionManager>().activeAccountId() }.getOrNull() },
            scope = CoroutineScope(Dispatchers.Main)
        )
    }
    single<PushTokenRegistrar> { AndroidPushTokenRegistrar(get()) }
}
