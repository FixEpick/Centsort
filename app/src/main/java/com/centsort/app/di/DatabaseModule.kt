package com.centsort.app.di

import android.content.Context
import androidx.room.Room
import com.centsort.app.data.local.CentsortDatabase
import com.centsort.app.security.KeystoreManager
import com.centsort.app.security.KeystoreManagerImpl
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.util.concurrent.Executors
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    // Single-thread executor for both query and transaction executors:
    // serializes all DB access so SQLite keeps exactly one connection
    // and SQLCipher performs key derivation only once per process.
    private val dbExecutor = Executors.newSingleThreadExecutor()

    @Provides
    @Singleton
    fun provideKeystoreManager(impl: KeystoreManagerImpl): KeystoreManager = impl

    @Provides
    @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context,
        keystore: KeystoreManager
    ): CentsortDatabase {
        System.loadLibrary("sqlcipher")
        val passphrase = keystore.getOrCreateDbKey()
        val factory = SupportOpenHelperFactory(passphrase)
        return Room.databaseBuilder(
            context,
            CentsortDatabase::class.java,
            "centsort.db"
        )
            .openHelperFactory(factory)
            .setQueryExecutor(dbExecutor)
            .setTransactionExecutor(dbExecutor)
            .addMigrations(
                CentsortDatabase.MIGRATION_1_2,
                CentsortDatabase.MIGRATION_2_3,
                CentsortDatabase.MIGRATION_3_4,
                CentsortDatabase.MIGRATION_4_5
            )
            .build()
    }
}
