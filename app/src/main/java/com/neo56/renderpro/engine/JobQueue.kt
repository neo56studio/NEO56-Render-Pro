package com.neo56.renderpro.engine

import android.content.Context
import android.content.Intent
import android.os.Build
import com.neo56.renderpro.core.Job
import com.neo56.renderpro.core.JobStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

object JobQueue {
    private val _jobs = MutableStateFlow<List<Job>>(emptyList())
    val jobs: StateFlow<List<Job>> = _jobs
    val cancelledIds: MutableSet<String> = ConcurrentHashMap.newKeySet()

    fun newId(): String = UUID.randomUUID().toString().take(8)

    fun enqueue(context: Context, job: Job) {
        _jobs.value = _jobs.value + job
        val intent = Intent(context, RenderService::class.java)
        if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent)
        else context.startService(intent)
    }

    fun cancel(job: Job) {
        cancelledIds.add(job.id)
        if (job.status == JobStatus.MENUNGGU) {
            job.status = JobStatus.DIBATALKAN
            job.detail = "Dibatalkan sebelum mulai"
            refresh()
        } else if (job.status == JobStatus.BERJALAN) {
            job.detail = "Membatalkan…"
            refresh()
            EngineControl.cancelCurrent()
        }
    }

    fun removeFinished() {
        _jobs.value = _jobs.value.filter {
            it.status == JobStatus.MENUNGGU || it.status == JobStatus.BERJALAN
        }
    }

    fun nextWaiting(): Job? = _jobs.value.firstOrNull { it.status == JobStatus.MENUNGGU }

    fun isCancelled(job: Job): Boolean = cancelledIds.contains(job.id)

    /** Paksa Compose membaca ulang state (Job mutable). */
    fun refresh() {
        _jobs.value = _jobs.value.toList()
    }
}

/** Jembatan pembatalan ke mesin yang sedang jalan. */
object EngineControl {
    @Volatile var cancelAction: (() -> Unit)? = null
    fun cancelCurrent() {
        try { cancelAction?.invoke() } catch (e: Exception) { }
    }
}
