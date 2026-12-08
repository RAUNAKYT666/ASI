package com.asi.manager

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme {
                ASIDashboard()
            }
        }
    }
}

@Composable
fun ASIDashboard() {
    Scaffold { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item {
                Text(
                    text = "ASI",
                    style = MaterialTheme.typography.displayMedium
                )
                Text(
                    text = "Android Subsystem for iOS",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            item {
                Card {
                    Column(Modifier.padding(18.dp)) {
                        Text("ASI Manager")
                        Text("Version 0.1.0")
                        Text("Status: Development")
                    }
                }
            }

            item {
                Text("Project modules",
                    style = MaterialTheme.typography.titleLarge)
            }

            item {
                ModuleCard("IPA Analyzer", "Not implemented")
            }
            item {
                ModuleCard("Mach-O Parser", "Not implemented")
            }
            item {
                ModuleCard("Native Runtime", "Not installed")
            }
            item {
                ModuleCard("Compatibility Engine", "Under development")
            }

            item {
                Text(
                    "ASI does not execute iOS applications yet.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
fun ModuleCard(name: String, status: String) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(name)
            Text(status, style = MaterialTheme.typography.bodySmall)
        }
    }
}
