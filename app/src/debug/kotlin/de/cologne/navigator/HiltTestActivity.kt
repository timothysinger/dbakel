package de.cologne.navigator

import androidx.activity.ComponentActivity
import dagger.hilt.android.AndroidEntryPoint

/** Leere Activity für UI-Tests mit Hilt (nur im Debug-Build). */
@AndroidEntryPoint
class HiltTestActivity : ComponentActivity()
