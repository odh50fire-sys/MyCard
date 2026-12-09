package com.couplecard.manager

import android.app.Application
import com.couplecard.manager.data.repository.CardRepository

class CoupleCardApp : Application() {

    lateinit var repository: CardRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = CardRepository(this)
    }
}
