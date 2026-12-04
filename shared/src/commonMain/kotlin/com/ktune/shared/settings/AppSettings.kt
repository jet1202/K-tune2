package com.ktune.shared.settings

import com.ktune.shared.player.EndAction
import com.ktune.shared.storage.KeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** アプリの設定。再生サービスからも読むので、画面とは別に持つ。 */
class AppSettings(private val store: KeyValueStore) {
    private val _endAction = MutableStateFlow(
        store.getString(KEY_END_ACTION)?.let { name -> EndAction.entries.firstOrNull { it.name == name } } ?: EndAction.Autoplay,
    )
    val endAction: StateFlow<EndAction> = _endAction.asStateFlow()

    fun setEndAction(action: EndAction) {
        _endAction.value = action
        store.putString(KEY_END_ACTION, action.name)
    }

    private companion object {
        const val KEY_END_ACTION = "end_action"
    }
}
