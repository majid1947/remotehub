package com.example.data.tv

import android.content.Context
import android.hardware.ConsumerIrManager
import com.example.model.RemoteKey

/**
 * Transmits standard NEC / Samsung32 infrared pulses at 38kHz on devices equipped with an IR blaster.
 */
class IrTransmitter(context: Context) {

    private val irManager: ConsumerIrManager? = runCatching {
        context.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager
    }.getOrNull()

    fun hasIrEmitter(): Boolean {
        return runCatching { irManager?.hasIrEmitter() == true }.getOrDefault(false)
    }

    fun sendKey(key: RemoteKey): Boolean {
        val manager = irManager ?: return false
        if (!hasIrEmitter()) return false

        val necCommand = mapKeyToNecCommand(key) ?: return false
        val pattern = encodeNecPattern(address = 0x04, command = necCommand)
        return runCatching {
            manager.transmit(38000, pattern)
            true
        }.getOrDefault(false)
    }

    private fun mapKeyToNecCommand(key: RemoteKey): Int? = when (key) {
        RemoteKey.POWER -> 0x08
        RemoteKey.HOME -> 0x7C
        RemoteKey.BACK -> 0x28
        RemoteKey.INPUT -> 0x0B
        RemoteKey.UP -> 0x40
        RemoteKey.DOWN -> 0x41
        RemoteKey.LEFT -> 0x07
        RemoteKey.RIGHT -> 0x06
        RemoteKey.OK -> 0x44
        RemoteKey.VOL_UP -> 0x02
        RemoteKey.VOL_DOWN -> 0x03
        RemoteKey.MUTE -> 0x09
        RemoteKey.CH_UP -> 0x00
        RemoteKey.CH_DOWN -> 0x01
        RemoteKey.PLAY_PAUSE -> 0xB0
        RemoteKey.REWIND -> 0x8F
        RemoteKey.FAST_FORWARD -> 0x8E
        RemoteKey.CAPTIONS -> 0x39
        RemoteKey.SETTINGS_MENU -> 0x43
        RemoteKey.NUM_0 -> 0x10
        RemoteKey.NUM_1 -> 0x11
        RemoteKey.NUM_2 -> 0x12
        RemoteKey.NUM_3 -> 0x13
        RemoteKey.NUM_4 -> 0x14
        RemoteKey.NUM_5 -> 0x15
        RemoteKey.NUM_6 -> 0x16
        RemoteKey.NUM_7 -> 0x17
        RemoteKey.NUM_8 -> 0x18
        RemoteKey.NUM_9 -> 0x19
        RemoteKey.YOUTUBE, RemoteKey.NETFLIX, RemoteKey.PRIME_VIDEO,
        RemoteKey.DISNEY_PLUS, RemoteKey.SPOTIFY -> null
    }

    private fun encodeNecPattern(address: Int, command: Int): IntArray {
        val pulses = ArrayList<Int>(68)
        // Leader pulse
        pulses.add(9000)
        pulses.add(4500)

        val frame = ((address and 0xFF)) or
            (((address.inv()) and 0xFF) shl 8) or
            ((command and 0xFF) shl 16) or
            (((command.inv()) and 0xFF) shl 24)

        for (bit in 0 until 32) {
            pulses.add(562)
            val isOne = ((frame ushr bit) and 1) == 1
            pulses.add(if (isOne) 1687 else 562)
        }
        // Stop bit
        pulses.add(562)
        return pulses.toIntArray()
    }
}
