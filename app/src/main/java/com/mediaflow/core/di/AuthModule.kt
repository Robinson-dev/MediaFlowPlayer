package com.mediaflow.core.di

import com.mediaflow.data.drive.DriveAuthManager
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

// DriveAuthManager y TokenManager usan @Inject constructor — Hilt los provee
// automáticamente sin necesidad de @Provides explícito en este módulo.
// Este módulo queda disponible para bindings futuros (ej: AuthProvider interface).
@Module
@InstallIn(SingletonComponent::class)
object AuthModule
