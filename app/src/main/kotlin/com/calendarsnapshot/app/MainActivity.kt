package com.calendarsnapshot.app

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.calendarsnapshot.app.ui.CalendarSnapshotApp
import com.calendarsnapshot.app.ui.CalendarSnapshotViewModel
import com.calendarsnapshot.app.ui.theme.CalendarSnapshotTheme
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInStatusCodes
import com.google.android.gms.common.api.ApiException
import java.io.File

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: CalendarSnapshotViewModel
    private lateinit var googleSignInClient: GoogleSignInClient

    private var cameraPhotoUri: Uri? = null

    private val requestPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted: Boolean ->
        if (isGranted) {
            launchCamera()
        } else {
            // Handle permission denial
        }
    }

    private val takePictureLauncher = registerForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success) cameraPhotoUri?.let { viewModel.onImageSelected(it) }
        else viewModel.onImageSelected(null)
        cameraPhotoUri = null
    }

    private val pickImageLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        viewModel.onImageSelected(uri)
    }

    private val signInLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        Log.d("MainActivity", "Received result from Google Sign-In. Result code: ${result.resultCode}")
        if (result.data != null) {
            val extras = result.data?.extras?.keySet()?.joinToString { key -> "$key=${result.data?.extras?.get(key)}" }
            Log.d("MainActivity", "Sign-in result data: ${result.data}, extras: [$extras]")
        } else {
            Log.d("MainActivity", "Sign-in result data is null.")
        }

        // Always try to get the account from the intent when we have data. When sign-in fails
        // (e.g. DEVELOPER_ERROR), Google often returns RESULT_CANCELED but the intent still
        // contains error info, so we get a proper ApiException and can show the real error.
        if (result.data != null) {
            val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
            task.addOnSuccessListener {
                Log.d("MainActivity", "Successfully got signed in account.")
                viewModel.onSignInResult(true)
            }.addOnFailureListener { e ->
                val message = when (e) {
                    is ApiException -> {
                        val statusCode = e.statusCode
                        val statusMessage = GoogleSignInStatusCodes.getStatusCodeString(statusCode)
                        Log.e("MainActivity", "Sign-in failed with ApiException: status code: $statusCode, message: $statusMessage", e)
                        "Sign-in failed: $statusMessage (code $statusCode). See README for troubleshooting."
                    }
                    else -> {
                        Log.e("MainActivity", "Sign-in failed with a non-API exception.", e)
                        "Sign-in failed: ${e.message ?: "Unknown error"}"
                    }
                }
                viewModel.onSignInResult(false, message)
            }
        } else {
            // No intent data: user likely pressed back or closed the account picker.
            if (result.resultCode == RESULT_OK) {
                viewModel.onSignInResult(false, "Sign-in failed: no account data returned.")
            } else {
                viewModel.onSignInResult(false, "Sign-in cancelled. If you did not cancel, check SHA-1 and OAuth client (see README).")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val calendarHelper = com.calendarsnapshot.app.calendar.GoogleCalendarHelper(this)
        viewModel = CalendarSnapshotViewModel(this, calendarHelper = calendarHelper)
        googleSignInClient = GoogleSignIn.getClient(this, calendarHelper.getSignInOptions())

        viewModel.onRequestCapture = {
            when (PackageManager.PERMISSION_GRANTED) {
                ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) -> {
                    launchCamera()
                }
                else -> {
                    requestPermissionLauncher.launch(Manifest.permission.CAMERA)
                }
            }
        }

        viewModel.onRequestPickImage = {
            pickImageLauncher.launch("image/*")
        }
        
        viewModel.onSignInRequest = {
            Log.d("MainActivity", "onSignInRequest called. Is user signed in? ${viewModel.isSignedIn}")
            if (viewModel.isSignedIn) {
                Log.d("MainActivity", "Attempting to sign out.")
                googleSignInClient.signOut().addOnCompleteListener { 
                    Log.d("MainActivity", "Sign-out complete.")
                    viewModel.onSignOutComplete() 
                }
            } else {
                Log.d("MainActivity", "Launching Google Sign-In intent.")
                signInLauncher.launch(googleSignInClient.signInIntent)
            }
        }

        enableEdgeToEdge()
        setContent {
            CalendarSnapshotTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    CalendarSnapshotApp(viewModel = viewModel)
                }
            }
        }
    }

    private fun launchCamera() {
        val photoFile = File(cacheDir, "calendar_photo_${System.currentTimeMillis()}.jpg")
        cameraPhotoUri = androidx.core.content.FileProvider.getUriForFile(
            this,
            "${packageName}.fileprovider",
            photoFile
        )
        takePictureLauncher.launch(cameraPhotoUri)
    }
}
