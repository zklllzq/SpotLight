package com.xmankevin.lightspot.data.podcast

import java.util.ArrayDeque
import java.util.concurrent.atomic.AtomicReference

class PodcastPlaybackCommandHub {
    private val engineRef = AtomicReference<PodcastPlaybackEngine?>(null)
    private val pending = ArrayDeque<PodcastPlaybackCommand>()

    fun attach(engine: PodcastPlaybackEngine) {
        engineRef.set(engine)
        val flushed: List<PodcastPlaybackCommand>
        synchronized(pending) {
            flushed = pending.toList()
            pending.clear()
        }
        flushed.forEach { engine.submit(it) }
    }

    fun detach(engine: PodcastPlaybackEngine) {
        engineRef.compareAndSet(engine, null)
    }

    val engine: PodcastPlaybackEngine?
        get() = engineRef.get()

    fun submit(command: PodcastPlaybackCommand) {
        val engine = engineRef.get()
        if (engine != null) {
            engine.submit(command)
            return
        }
        synchronized(pending) {
            if (command is PodcastPlaybackCommand.Seek) {
                val it = pending.iterator()
                while (it.hasNext()) {
                    if (it.next() is PodcastPlaybackCommand.Seek) it.remove()
                }
            }
            pending.addLast(command)
        }
    }
}
