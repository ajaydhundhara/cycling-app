package com.velo.core.common

import javax.inject.Qualifier

/** Qualifier for injecting coroutine dispatchers, so tests can substitute them. */
@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class Dispatcher(val dispatcher: VeloDispatcher)

enum class VeloDispatcher { Default, IO }

/** Qualifier for the application-lifetime coroutine scope. */
@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class ApplicationScope
