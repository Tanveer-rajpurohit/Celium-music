package app.celium.music.data

import android.content.Context
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import app.celium.music.db.CeliumDatabase

fun createAndroidDatabase(context: Context): CeliumDatabase =
    CeliumDatabase(AndroidSqliteDriver(CeliumDatabase.Schema, context, "celium.db"))
