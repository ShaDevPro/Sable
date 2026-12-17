package com.dualphone.app.agent

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/** ViewModel mince : la logique vit dans [AgentSession], l'état dans Room. */
@HiltViewModel
class AgentViewModel @Inject constructor(
    val session: AgentSession,
    val prefs: AgentPrefsStore,
    val db: AgentDatabase,
) : ViewModel()
