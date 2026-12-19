package me.lampu.lampcord

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import me.lampu.lampcord.shared.model.Message
import me.lampu.lampcord.shared.notifications.IncomingNotificationData
import me.lampu.lampcord.shared.notifications.NotificationIds
import me.lampu.lampcord.shared.notifications.PendingIntentRequest
import me.lampu.lampcord.shared.state.NotificationStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiAccountNotificationTest {

    @After
    fun tearDown() {
        NotificationMessageCache.clearAll()
    }

    @Test
    fun notificationIdsIsolateSameChannelAcrossAccounts() {
        val channelId = "456789"
        val accountA = NotificationIds.forMessage(channelId, accountId = "111")
        val accountB = NotificationIds.forMessage(channelId, accountId = "222")
        val unscoped = NotificationIds.forMessage(channelId, accountId = null)

        assertNotEquals(accountA, accountB)
        assertNotEquals(accountA, unscoped)
        assertEquals(NotificationIds.forMessage(channelId), unscoped)

        assertNotEquals(
            PendingIntentRequest.content(channelId, "111"),
            PendingIntentRequest.content(channelId, "222")
        )
        assertNotEquals(
            PendingIntentRequest.reply(channelId, "111"),
            PendingIntentRequest.reply(channelId, "222")
        )
    }

    @Test
    fun messageCacheSeparatesMessagesAndMetaByAccount() {
        val channelId = "shared_channel_1"
        val msgA = NotificationMessage("Alice", null, "for A", 1000L, false)
        val msgB = NotificationMessage("Bob", null, "for B", 2000L, false)

        NotificationMessageCache.addMessage(channelId, msgA, accountId = "accA")
        NotificationMessageCache.setMeta(
            channelId,
            ChannelNotificationMeta(
                channelId = channelId,
                guildId = "g1",
                conversationTitle = "#general",
                conversationName = "#general",
                isDirectMessage = false,
                lastMessageId = "m1",
                accountId = "accA",
                accountName = "Main"
            ),
            accountId = "accA"
        )

        NotificationMessageCache.addMessage(channelId, msgB, accountId = "accB")
        NotificationMessageCache.setMeta(
            channelId,
            ChannelNotificationMeta(
                channelId = channelId,
                guildId = "g1",
                conversationTitle = "#general",
                conversationName = "#general",
                isDirectMessage = false,
                lastMessageId = "m2",
                accountId = "accB",
                accountName = "Sub"
            ),
            accountId = "accB"
        )

        assertEquals(listOf(msgA), NotificationMessageCache.getMessages(channelId, accountId = "accA"))
        assertEquals(listOf(msgB), NotificationMessageCache.getMessages(channelId, accountId = "accB"))
        assertEquals("Main", NotificationMessageCache.getMeta(channelId, accountId = "accA")?.accountName)
        assertEquals("Sub", NotificationMessageCache.getMeta(channelId, accountId = "accB")?.accountName)

        // Clearing account A must leave account B intact.
        NotificationMessageCache.clearChannel(channelId, accountId = "accA")
        assertTrue(NotificationMessageCache.getMessages(channelId, accountId = "accA").isEmpty())
        assertEquals(listOf(msgB), NotificationMessageCache.getMessages(channelId, accountId = "accB"))
    }

    @Test
    fun markMessageSeenIsScopedPerAccount() {
        assertTrue(NotificationMessageCache.markMessageSeen("same_msg_id", accountId = "acc1"))
        assertFalse(NotificationMessageCache.markMessageSeen("same_msg_id", accountId = "acc1"))
        assertTrue(NotificationMessageCache.markMessageSeen("same_msg_id", accountId = "acc2"))
    }

    @Test
    fun backgroundUnreadTracksDeduplicatesAndClearsPerAccount() {
        val store = NotificationStore(CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))

        val n1 = IncomingNotificationData(
            message = Message(id = "m1", channel_id = "c1", content = "hello", guild_id = "g1"),
            channel = null,
            guild = null,
            authorDisplayName = "Alice",
            authorAvatarUrl = null,
            channelLabel = "#general",
            isDm = false,
            isMention = true,
            receivingUserId = "accB",
            receivingAccountName = "Sub"
        )
        val n2 = n1.copy(message = n1.message.copy(id = "m2", channel_id = "c2", content = "second"))

        store.recordBackgroundNotification(n1, "hello")
        // Duplicate message id should not increment count twice.
        store.recordBackgroundNotification(n1, "hello")
        assertEquals(1, store.backgroundUnreads.value["accB"]?.count)

        store.recordBackgroundNotification(n2, "second")
        val unread = store.backgroundUnreads.value["accB"]
        assertEquals(2, unread?.count)
        assertEquals("second", unread?.latestPreview)
        assertEquals(setOf("c1", "c2"), unread?.unreadChannelIds)

        store.dismissBackgroundChannel("accB", "c1")
        assertEquals(setOf("c2"), store.backgroundUnreads.value["accB"]?.unreadChannelIds)

        store.dismissBackgroundChannel("accB", "c2")
        assertNull(store.backgroundUnreads.value["accB"])

        // Clear on account switch removes entry cleanly.
        val n3 = n1.copy(message = n1.message.copy(id = "m3"))
        store.recordBackgroundNotification(n3, "third")
        assertEquals(1, store.backgroundUnreads.value["accB"]?.count)
        store.clearBackgroundAccount("accB")
        assertNull(store.backgroundUnreads.value["accB"])
    }
}
