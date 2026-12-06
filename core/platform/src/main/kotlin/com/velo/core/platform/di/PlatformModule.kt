package com.velo.core.platform.di

import com.velo.core.platform.AndroidCalendarSource
import com.velo.core.platform.SafExportDocumentSink
import com.velo.domain.repository.CalendarSource
import com.velo.domain.repository.ExportDocumentSink
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class PlatformModule {
    @Binds
    abstract fun bindCalendarSource(impl: AndroidCalendarSource): CalendarSource

    @Binds
    abstract fun bindExportDocumentSink(impl: SafExportDocumentSink): ExportDocumentSink
}
