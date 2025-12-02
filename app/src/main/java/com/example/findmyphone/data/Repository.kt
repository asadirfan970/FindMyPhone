package com.example.findmyphone.data

import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class Repository @Inject constructor(private val logDao: LogDao) {
    val allLogs = logDao.getAllLogs()

    suspend fun addLog(log: LogEntity) {
        logDao.insertLog(log)
    }

    suspend fun clearLogs() {
        logDao.clearLogs()
    }
}
