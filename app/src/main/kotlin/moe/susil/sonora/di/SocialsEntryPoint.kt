package moe.susil.sonora.di

import moe.susil.sonora.eq.AudioFxService
import moe.susil.sonora.eq.AudioLabStore
import moe.susil.sonora.social.SharedPlaylists
import moe.susil.sonora.social.Socials
import moe.susil.sonora.together.Together
import moe.susil.sonora.together.TogetherServers
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

// for menus and sheets that aren't tied to a view model, like show in profile or listen together sheets
@EntryPoint
@InstallIn(SingletonComponent::class)
interface SocialsEntryPoint {
    fun socials(): Socials

    fun sharedPlaylists(): SharedPlaylists

    fun together(): Together

    fun togetherServers(): TogetherServers

    fun audioLab(): AudioLabStore

    fun audioFx(): AudioFxService
}
