package app.celium.music.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.celium.music.db.CeliumDatabase
import java.io.File
import java.util.Properties

/** Where the desktop app keeps its data: %APPDATA%, ~/Library/Application Support or XDG data home. */
fun desktopDataDir(): File {
    System.getProperty("celium.dataDir")?.let { return File(it).apply { mkdirs() } }
    val os = System.getProperty("os.name").lowercase()
    val home = System.getProperty("user.home")
    val base = when {
        os.contains("win") -> System.getenv("APPDATA")?.let(::File) ?: File(home, "AppData/Roaming")
        os.contains("mac") -> File(home, "Library/Application Support")
        else -> System.getenv("XDG_DATA_HOME")?.let(::File) ?: File(home, ".local/share")
    }
    return File(base, "CeliumMusic").apply { mkdirs() }
}

fun createDesktopDatabase(file: File = File(desktopDataDir(), "celium.db")): CeliumDatabase {
    val driver = JdbcSqliteDriver("jdbc:sqlite:${file.absolutePath}", Properties())
    val version = driver.executeQuery(null, "PRAGMA user_version", { c -> app.cash.sqldelight.db.QueryResult.Value(if (c.next().value) c.getLong(0) else 0L) }, 0).value ?: 0L
    if (version == 0L) {
        CeliumDatabase.Schema.create(driver)
        driver.execute(null, "PRAGMA user_version = ${CeliumDatabase.Schema.version}", 0)
    } else if (version < CeliumDatabase.Schema.version) {
        CeliumDatabase.Schema.migrate(driver, version, CeliumDatabase.Schema.version)
        driver.execute(null, "PRAGMA user_version = ${CeliumDatabase.Schema.version}", 0)
    }
    return CeliumDatabase(driver)
}
