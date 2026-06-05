package com.sagar.metalfolio

import android.app.Application

/**
 * Application entry point.
 *
 * From Phase 1 this owns the [AppContainer] (manual DI): database, repository
 * and price provider are constructed here once and handed to ViewModels via
 * constructor injection.
 */
class MetalFolioApp : Application()
