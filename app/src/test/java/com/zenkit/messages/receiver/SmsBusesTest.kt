package com.zenkit.messages.receiver

import com.zenkit.messages.domain.sms.SmsSendStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

class SmsBusesTest {

    @Test
    fun refreshBusDeliversChangeNotifications() = runBlocking {
        val received = mutableListOf<Unit>()
        val job = launch(Dispatchers.Unconfined) { SmsRefreshBus.events.collect { received += it } }
        try {
            SmsRefreshBus.notifyChanged()
            SmsRefreshBus.notifyChanged()
            assertEquals(2, received.size)
        } finally {
            job.cancel()
        }
    }

    @Test
    fun sendResultBusDeliversEventsInOrder() = runBlocking {
        val first = SmsSendResultBus.Event("t1", SmsSendStatus.SENT, 0, 1)
        val second = SmsSendResultBus.Event("t2", SmsSendStatus.GENERIC_FAILURE, 1, 2)
        val received = mutableListOf<SmsSendResultBus.Event>()
        val job = launch(Dispatchers.Unconfined) { SmsSendResultBus.events.collect { received += it } }
        try {
            SmsSendResultBus.notify(first)
            SmsSendResultBus.notify(second)
            assertEquals(listOf(first, second), received)
        } finally {
            job.cancel()
        }
    }
}
