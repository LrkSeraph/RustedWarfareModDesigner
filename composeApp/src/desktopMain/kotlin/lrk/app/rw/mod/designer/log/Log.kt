package lrk.app.rw.mod.designer.log

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import lrk.app.rw.mod.designer.storage.AppConfig

object Log {
    const val PREFIX_VERBOSE = "[VERBOSE]\t"
    const val PREFIX_DEBUG = "[DEBUG]\t"
    const val PREFIX_INFO = "[INFO]\t"
    const val PREFIX_ERROR = "[ERROR]\t"

    val logLevel: LogLevel =
        LogLevel.entries.firstOrNull { it.serializedName == (AppConfig.config[AppConfig.KEY_LOG_LEVEL]?.trim() ?: "") }
            ?: LogLevel.DEBUG
    private val logChannel: Channel<Pair<String, String>> = Channel(capacity = Channel.UNLIMITED)
    private val logThread = Thread {
        runBlocking {
            for ((prefix, message) in logChannel) {
                try {
                    when (prefix) {
                        PREFIX_ERROR -> {
                            System.err.println("$PREFIX_ERROR$message")
                        }

                        else -> {
                            println("$prefix$message")
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    fun initialize() {
        if (logThread.state == Thread.State.NEW) logThread.start()
    }

    infix fun verbose(message: String) = runBlocking {
        if (logThread.isAlive && logLevel.ordinal <= LogLevel.VERBOSE.ordinal) {
            logChannel.send(PREFIX_VERBOSE to message)
        }
    }

    infix fun debug(message: String) = runBlocking {
        if (logThread.isAlive && logLevel.ordinal <= LogLevel.DEBUG.ordinal) {
            logChannel.send(PREFIX_DEBUG to message)
        }
    }

    infix fun info(message: String) = runBlocking {
        if (logThread.isAlive && logLevel.ordinal <= LogLevel.INFO.ordinal) {
            logChannel.send(PREFIX_INFO to message)
        }
    }

    infix fun error(message: String) = runBlocking {
        if (logThread.isAlive && logLevel.ordinal <= LogLevel.ERROR.ordinal) {
            logChannel.send(PREFIX_ERROR to message)
        }
    }

    enum class LogLevel(val serializedName: String) {
        VERBOSE("Verbose"),
        DEBUG("Debug"),
        INFO("Info"),
        ERROR("Error")
    }
}