/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.testutil

import de.fampopprol.dhbwhorb.data.dualis.remote.DualisApiClient
import de.fampopprol.dhbwhorb.data.mensa.OpenMensaApiClient
import de.fampopprol.dhbwhorb.data.dualis.remote.models.AuthData
import de.fampopprol.dhbwhorb.data.dualis.remote.services.AuthenticationService
import de.fampopprol.dhbwhorb.data.dualis.remote.services.DualisDocumentService
import de.fampopprol.dhbwhorb.data.dualis.remote.services.DualisGradeService
import de.fampopprol.dhbwhorb.data.dualis.remote.services.DualisLectureService
import de.fampopprol.dhbwhorb.data.dualis.remote.services.DualisPageGateway
import de.fampopprol.dhbwhorb.data.dualis.remote.session.ReAuthenticator
import de.fampopprol.dhbwhorb.data.dualis.remote.session.SessionManager
import de.fampopprol.dhbwhorb.data.repository.AuthRepositoryImpl
import de.fampopprol.dhbwhorb.data.repository.DocumentRepositoryImpl
import de.fampopprol.dhbwhorb.data.storage.documents.DocumentCache
import de.fampopprol.dhbwhorb.data.repository.GradeRepositoryImpl
import de.fampopprol.dhbwhorb.data.repository.MensaCardRepositoryImpl
import de.fampopprol.dhbwhorb.data.repository.MensaRepositoryImpl
import de.fampopprol.dhbwhorb.data.repository.PreferencesRepositoryImpl
import de.fampopprol.dhbwhorb.data.repository.SessionRepositoryImpl
import de.fampopprol.dhbwhorb.data.repository.TimetableChangeRepositoryImpl
import de.fampopprol.dhbwhorb.data.repository.TimetableRepositoryImpl
import de.fampopprol.dhbwhorb.data.storage.credentials.CredentialsStorageProvider
import de.fampopprol.dhbwhorb.data.storage.credentials.FakeSecureStorage
import de.fampopprol.dhbwhorb.data.storage.credentials.SecureStorageInterface
import de.fampopprol.dhbwhorb.data.storage.database.AppDatabase
import de.fampopprol.dhbwhorb.data.storage.preferences.NotificationPreferences
import de.fampopprol.dhbwhorb.data.storage.preferences.NotificationPreferencesInteractor
import de.fampopprol.dhbwhorb.data.storage.preferences.ThemePreferences
import de.fampopprol.dhbwhorb.data.storage.settings.PlatformSettings
import de.fampopprol.dhbwhorb.data.storage.settings.SettingsStorage
import de.fampopprol.dhbwhorb.domain.repository.AuthRepository
import de.fampopprol.dhbwhorb.domain.repository.DocumentRepository
import de.fampopprol.dhbwhorb.domain.repository.GradeRepository
import de.fampopprol.dhbwhorb.domain.repository.MensaCardRepository
import de.fampopprol.dhbwhorb.domain.repository.MensaRepository
import de.fampopprol.dhbwhorb.domain.repository.PreferencesRepository
import de.fampopprol.dhbwhorb.domain.repository.SessionRepository
import de.fampopprol.dhbwhorb.domain.repository.TimetableChangeRepository
import de.fampopprol.dhbwhorb.domain.repository.TimetableRepository
import de.fampopprol.dhbwhorb.domain.usecase.AwaitFullWeekTimetable
import de.fampopprol.dhbwhorb.domain.usecase.ClearMensaCardBalance
import de.fampopprol.dhbwhorb.domain.usecase.ClearTimetableChanges
import de.fampopprol.dhbwhorb.domain.usecase.ComputeGpa
import de.fampopprol.dhbwhorb.domain.usecase.DownloadDocument
import de.fampopprol.dhbwhorb.domain.usecase.GetAllGrades
import de.fampopprol.dhbwhorb.domain.usecase.GetModuleDetails
import de.fampopprol.dhbwhorb.domain.usecase.GetCachedLectures
import de.fampopprol.dhbwhorb.domain.usecase.GetGradesForSemester
import de.fampopprol.dhbwhorb.domain.usecase.GetLastMensaCardBalance
import de.fampopprol.dhbwhorb.domain.usecase.GetMensaDayPlan
import de.fampopprol.dhbwhorb.domain.usecase.GetMensaDays
import de.fampopprol.dhbwhorb.domain.usecase.GetSemesters
import de.fampopprol.dhbwhorb.domain.usecase.GetWeekTimetable
import de.fampopprol.dhbwhorb.domain.usecase.ListDocuments
import de.fampopprol.dhbwhorb.domain.usecase.LoginWithCredentials
import de.fampopprol.dhbwhorb.domain.usecase.MarkTimetableChangesSeen
import de.fampopprol.dhbwhorb.domain.usecase.ObserveTimetableChanges
import de.fampopprol.dhbwhorb.domain.usecase.Logout
import de.fampopprol.dhbwhorb.domain.usecase.PurgeExpiredDocuments
import de.fampopprol.dhbwhorb.domain.usecase.RefreshTimetable
import de.fampopprol.dhbwhorb.domain.usecase.RestoreSession
import de.fampopprol.dhbwhorb.domain.usecase.SaveMensaCardBalance
import de.fampopprol.dhbwhorb.presentation.TestScopes
import de.fampopprol.dhbwhorb.presentation.app.AppStore
import de.fampopprol.dhbwhorb.presentation.auth.AuthStore
import de.fampopprol.dhbwhorb.presentation.documents.DocumentsStore
import de.fampopprol.dhbwhorb.presentation.grades.GradesStore
import de.fampopprol.dhbwhorb.presentation.mensa.MensaStore
import de.fampopprol.dhbwhorb.presentation.settings.SettingsStore
import de.fampopprol.dhbwhorb.presentation.timetable.TimetableStore
import de.fampopprol.dhbwhorb.presentation.timetable.changes.TimetableChangesStore
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.CoroutineScope
import org.koin.core.Koin
import org.koin.dsl.koinApplication
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * The object graph the UI tests run against: mock database, mock HTTP engine, fake secure storage.
 *
 * Since dependencies are injected rather than passed down as parameters, a test overrides the graph
 * instead of the call site — which is why `App()` no longer needs `test…` parameters.
 */
fun testAppModule(authenticated: Boolean = false): Module = module {
    single<SecureStorageInterface> { FakeSecureStorage() }
    single<AppDatabase> { MockAppDatabase() }

    single {
        HttpClient(MockEngine { respond(ByteReadChannel(""), HttpStatusCode.OK) }) {
            expectSuccess = false
        }
    }

    single {
        SessionManager(secureStorage = get()).apply {
            // `authenticated` has to reach the SessionManager the graph actually uses: everything
            // above :data asks SessionRepository, which reads this one. Setting it only on the
            // mock authentication service left the rest of the graph logged out.
            if (authenticated) {
                storeCredentials("test@hb.dhbw-stuttgart.de", "password")
                storeAuthData(
                    AuthData(sessionId = "test-session", authToken = "test-token", userFullName = "Test User")
                )
            }
        }
    }
    single<AuthenticationService> { MockAuthenticationService(authenticated) }
    single<CredentialsStorageProvider> { MockCredentialsProvider() }
    single { DualisApiClient(client = get()) }
    single { OpenMensaApiClient(client = get()) }

    single { get<AppDatabase>().lectureDao() }
    single { get<AppDatabase>().lecturerDao() }
    single { get<AppDatabase>().lectureLecturerCrossRefDao() }
    single { get<AppDatabase>().gradeDao() }
    single { get<AppDatabase>().gradeCacheMetadataDao() }
    single { get<AppDatabase>().cachedDocumentDao() }
    single { get<AppDatabase>().syncMetadataDao() }
    single { get<AppDatabase>().mensaDayCacheDao() }
    single { get<AppDatabase>().timetableChangeDao() }

    // Unconfined, not a real background dispatcher: a store's `dispatch` then runs its effect
    // handler to completion inline, on whichever thread triggers it (a `LaunchedEffect`'s body).
    // A real dispatcher instead raced that background thread against the test's own assertions,
    // which was flaky in CI — sometimes the effect won the race, sometimes it didn't.
    single<CoroutineScope> { TestScopes.immediate() }

    single { ReAuthenticator(sessionManager = get(), authenticationService = get()) }
    single { DualisPageGateway(apiClient = get(), sessionManager = get(), reAuthenticator = get()) }

    single {
        DualisLectureService(
            apiClient = get(), sessionManager = get(), gateway = get(),
            lectureEventDao = get(), lecturerDao = get(), lectureLecturerCrossRefDao = get()
        )
    }
    single {
        DualisGradeService(
            gateway = get(), sessionManager = get(),
            gradeDao = get(), gradeCacheMetadataDao = get()
        )
    }
    single {
        DualisDocumentService(
            apiClient = get(), sessionManager = get(), reAuthenticator = get(), gateway = get()
        )
    }

    single<PlatformSettings> { TestPlatformSettings() }
    single { SettingsStorage(settings = get(), legacy = get()) }
    single { ThemePreferences(storage = get()) }
    single { NotificationPreferences(storage = get()) }
    single { NotificationPreferencesInteractor(preferences = get()) }

    single<AuthRepository> {
        AuthRepositoryImpl(
            authenticationService = get(),
            reAuthenticator = get(),
            credentialsProvider = get(),
            database = get(),
            mensaCardRepository = get()
        )
    }
    single<SessionRepository> { SessionRepositoryImpl(sessionManager = get()) }
    single<TimetableRepository> {
        TimetableRepositoryImpl(
            lectureService = get(), lectureEventDao = get(), syncMetadataDao = get(), scope = get()
        )
    }
    single<TimetableChangeRepository> { TimetableChangeRepositoryImpl(dao = get()) }
    single<GradeRepository> { GradeRepositoryImpl(gradeService = get()) }
    single { DocumentCache(dao = get()) }
    single<DocumentRepository> { DocumentRepositoryImpl(documentService = get(), cache = get()) }
    single<PreferencesRepository> {
        PreferencesRepositoryImpl(themePreferences = get(), notificationPreferences = get())
    }
    single<MensaRepository> {
        MensaRepositoryImpl(apiClient = get(), dao = get(), sessionManager = get())
    }
    single<MensaCardRepository> { MensaCardRepositoryImpl(settings = get()) }

    factory { LoginWithCredentials(authRepository = get()) }
    factory { RestoreSession(sessionRepository = get(), authRepository = get()) }
    factory { Logout(authRepository = get()) }
    factory { GetWeekTimetable(repository = get()) }
    factory { AwaitFullWeekTimetable(repository = get()) }
    factory { RefreshTimetable(repository = get()) }
    factory { GetCachedLectures(repository = get()) }
    factory { ObserveTimetableChanges(repository = get()) }
    factory { MarkTimetableChangesSeen(repository = get()) }
    factory { ClearTimetableChanges(repository = get()) }
    factory { GetSemesters(repository = get()) }
    factory { GetGradesForSemester(repository = get()) }
    factory { GetAllGrades(getSemesters = get(), getGradesForSemester = get()) }
    factory { GetModuleDetails(repository = get()) }
    factory { ComputeGpa() }
    factory { ListDocuments(repository = get()) }
    factory { DownloadDocument(repository = get()) }
    factory { PurgeExpiredDocuments(repository = get()) }
    factory { GetMensaDays(repository = get()) }
    factory { GetMensaDayPlan(repository = get()) }
    factory { GetLastMensaCardBalance(repository = get()) }
    factory { SaveMensaCardBalance(repository = get()) }
    factory { ClearMensaCardBalance(repository = get()) }

    single { AppStore(sessionRepository = get(), logout = get(), purgeExpiredDocuments = get(), scope = get()) }
    single { AuthStore(loginWithCredentials = get(), scope = get()) }
    single {
        TimetableStore(
            getWeekTimetable = get(), awaitFullWeekTimetable = get(), refreshTimetable = get(),
            scope = get()
        )
    }
    single {
        GradesStore(
            getAllGrades = get(), getModuleDetails = get(), computeGpa = get(), sessionRepository = get(), scope = get()
        )
    }
    single {
        DocumentsStore(
            listDocuments = get(), downloadDocument = get(), sessionRepository = get(),
            scope = get()
        )
    }
    single { SettingsStore(preferences = get(), scope = get()) }
    single {
        TimetableChangesStore(
            observeChanges = get(), markSeen = get(), clearChanges = get(), scope = get()
        )
    }
    single {
        MensaStore(
            getMensaDays = get(),
            getMensaDayPlan = get(),
            getLastMensaCardBalance = get(),
            saveMensaCardBalance = get(),
            clearMensaCardBalance = get(),
            scope = get()
        )
    }
}

/**
 * The same graph outside a composition, for plain unit tests that construct a ViewModel directly.
 */
fun testKoin(authenticated: Boolean = false): Koin =
    koinApplication { modules(testAppModule(authenticated)) }.koin
