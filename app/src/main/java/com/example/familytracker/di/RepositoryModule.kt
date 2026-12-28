package com.example.familytracker.di

import com.example.familytracker.BuildConfig
import com.example.familytracker.data.repository.FakeFamilyRepository
import com.example.familytracker.data.repository.FamilyRepository
import com.example.familytracker.data.repository.SupabaseFamilyRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object RepositoryModule {

    @Provides
    @Singleton
    fun provideFamilyRepository(
        supabaseRepository: SupabaseFamilyRepository,
        fakeRepository: FakeFamilyRepository
    ): FamilyRepository {
        val hasSupabase = BuildConfig.SUPABASE_URL.isNotBlank() &&
            BuildConfig.SUPABASE_ANON_KEY.isNotBlank()
        return if (hasSupabase) supabaseRepository else fakeRepository
    }
}
