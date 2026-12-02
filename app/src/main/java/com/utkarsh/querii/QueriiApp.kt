package com.utkarsh.querii

import android.app.Application
import com.utkarsh.querii.core.AiAgentEngine
import com.utkarsh.querii.core.QueriiDb

class QueriiApp : Application() {
    lateinit var db: QueriiDb
        private set
    lateinit var aiEngine: AiAgentEngine
        private set

    override fun onCreate() {
        super.onCreate()
        db = QueriiDb(this)
        db.initDb()
        aiEngine = AiAgentEngine(this, db)
    }
}
