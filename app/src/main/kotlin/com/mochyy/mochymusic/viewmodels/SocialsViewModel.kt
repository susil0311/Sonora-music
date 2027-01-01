
package com.mochyy.mochymusic.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mochyy.mochymusic.social.SocialAccount
import com.mochyy.mochymusic.social.Socials
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SocialsViewModel @Inject constructor(
    private val socials: Socials,
) : ViewModel() {

    val account: StateFlow<SocialAccount> = socials.account

    init {
        viewModelScope.launch { socials.refreshMe() }
    }

    fun signIn(code: String, name: String?) {
        viewModelScope.launch { socials.signIn(code, name) }
    }
}
