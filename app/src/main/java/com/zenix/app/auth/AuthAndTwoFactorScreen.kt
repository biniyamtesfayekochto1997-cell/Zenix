package com.zenix.app.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

internal data class TwoFactorSessionChallenge(
    val uid: String,
    val email: String,
    val code: String
)

@Composable
internal fun ZenixRootHost(
    db: FirebaseFirestore,
    auth: FirebaseAuth,
    content: @Composable (authenticatedUid: String, onSignOut: () -> Unit) -> Unit
) {
    var authenticatedUid by remember { mutableStateOf("") }
    var activeTwoFactorChallenge by remember { mutableStateOf<TwoFactorSessionChallenge?>(null) }
    val verifiedTwoFactorUids = remember { mutableStateListOf<String>() }
    var authCheckDone by remember { mutableStateOf(false) }

    fun clearAccountSecurityFlagsOnSignOut(userUid: String) {
        if (userUid.isBlank()) return
        verifiedTwoFactorUids.remove(userUid)
        db.collection("users").document(userUid).set(
            mapOf(
                "passcodeEnabled" to false,
                "passcodeValue" to "",
                "twoFactorResetPending" to false,
                "twoFactorResetCode" to "",
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        )
    }

    fun evaluateUserSession(userUid: String, userEmail: String) {
        db.collection("users").document(userUid).get()
            .addOnSuccessListener { snap ->
                val data = snap?.data.orEmpty()
                val resetPending = (data["twoFactorResetPending"] as? Boolean) ?: false
                if (resetPending) {
                    db.collection("users").document(userUid).set(
                        mapOf(
                            "twoFactorResetPending" to false,
                            "twoFactorResetCode" to ""
                        ),
                        SetOptions.merge()
                    )
                }
                val tfaEnabled = (data["twoFactorEnabled"] as? Boolean) ?: false
                val tfaCode = (data["twoFactorCode"] as? String).orEmpty().trim()
                if (tfaEnabled && tfaCode.isNotEmpty() && !verifiedTwoFactorUids.contains(userUid)) {
                    authenticatedUid = ""
                    activeTwoFactorChallenge = TwoFactorSessionChallenge(
                        uid = userUid,
                        email = userEmail,
                        code = tfaCode
                    )
                } else {
                    activeTwoFactorChallenge = null
                    authenticatedUid = userUid
                }
                authCheckDone = true
            }
            .addOnFailureListener {
                activeTwoFactorChallenge = null
                authenticatedUid = userUid
                authCheckDone = true
            }
    }

    LaunchedEffect(auth) {
        val current = auth.currentUser
        if (current != null) {
            current.reload().addOnCompleteListener {
                val refreshedUser = auth.currentUser
                if (refreshedUser != null && refreshedUser.isEmailVerified) {
                    evaluateUserSession(
                        userUid = refreshedUser.uid,
                        userEmail = refreshedUser.email.orEmpty().trim()
                    )
                } else {
                    auth.signOut()
                    authenticatedUid = ""
                    activeTwoFactorChallenge = null
                    authCheckDone = true
                }
            }
        } else {
            authenticatedUid = ""
            activeTwoFactorChallenge = null
            authCheckDone = true
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        if (!authCheckDone) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Checking Zenix security...", style = MaterialTheme.typography.bodyMedium)
            }
        } else if (authenticatedUid.isBlank()) {
            ZenixAuthGateScreen(
                db = db,
                auth = auth,
                restoredChallenge = activeTwoFactorChallenge,
                onClearRestoredChallenge = { activeTwoFactorChallenge = null },
                onAuthenticated = { uid ->
                    if (!verifiedTwoFactorUids.contains(uid)) {
                        verifiedTwoFactorUids.add(uid)
                    }
                    activeTwoFactorChallenge = null
                    authenticatedUid = uid
                }
            )
        } else {
            key(authenticatedUid) {
                content(authenticatedUid) {
                    val uidToClear = authenticatedUid
                    clearAccountSecurityFlagsOnSignOut(uidToClear)
                    auth.signOut()
                    authenticatedUid = ""
                    activeTwoFactorChallenge = null
                }
            }
        }
    }
}

@Composable
private fun ZenixAuthGateScreen(
    db: FirebaseFirestore,
    auth: FirebaseAuth,
    restoredChallenge: TwoFactorSessionChallenge? = null,
    onClearRestoredChallenge: () -> Unit = {},
    onAuthenticated: (String) -> Unit
) {
    var isSignUpMode by remember { mutableStateOf(false) }
    var displayNameInput by remember { mutableStateOf("") }
    var emailInput by remember { mutableStateOf("") }
    var passwordInput by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    var pendingTwoFactorUid by remember { mutableStateOf<String?>(null) }
    var expectedTwoFactorCode by remember { mutableStateOf("") }
    var twoFactorEntryInput by remember { mutableStateOf("") }
    var twoFactorCodeVisible by remember { mutableStateOf(false) }

    var isTwoFactorResetMode by remember { mutableStateOf(false) }
    var twoFactorResetCodeInput by remember { mutableStateOf("") }
    var generatedResetCode by remember { mutableStateOf("") }

    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isErrorMessage by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }

    LaunchedEffect(restoredChallenge) {
        if (restoredChallenge != null) {
            pendingTwoFactorUid = restoredChallenge.uid
            expectedTwoFactorCode = restoredChallenge.code
            twoFactorEntryInput = ""
            twoFactorCodeVisible = false
            isTwoFactorResetMode = false
            twoFactorResetCodeInput = ""
            generatedResetCode = ""
            isErrorMessage = false
            statusMessage = "Enter your Two-Factor Authentication code."
        }
    }

    fun resetTwoFactorLocalState() {
        pendingTwoFactorUid = null
        expectedTwoFactorCode = ""
        twoFactorEntryInput = ""
        twoFactorCodeVisible = false
        isTwoFactorResetMode = false
        twoFactorResetCodeInput = ""
        generatedResetCode = ""
        onClearRestoredChallenge()
    }

    fun sendPasswordResetEmail(rawEmail: String) {
        val cleanEmail = rawEmail.trim()
        if (cleanEmail.isBlank()) {
            isErrorMessage = true
            statusMessage = "Enter your email address first."
            return
        }
        isLoading = true
        auth.sendPasswordResetEmail(cleanEmail)
            .addOnCompleteListener { task ->
                isLoading = false
                if (task.isSuccessful) {
                    isErrorMessage = false
                    statusMessage = "Password reset link sent to $cleanEmail."
                } else {
                    isErrorMessage = true
                    statusMessage = task.exception?.localizedMessage ?: "Failed to send password reset email."
                }
            }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Zenix", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = when {
                pendingTwoFactorUid != null && isTwoFactorResetMode -> "Reset Two-Factor Authentication & Password"
                pendingTwoFactorUid != null -> "Enter your Two-Factor Authentication code"
                isSignUpMode -> "Create a Zenix account with email verification"
                else -> "Sign in with your verified email account"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(20.dp))

        if (pendingTwoFactorUid != null) {
            if (isTwoFactorResetMode) {
                OutlinedTextField(
                    value = twoFactorResetCodeInput,
                    onValueChange = { twoFactorResetCodeInput = it.filter { ch -> ch.isDigit() }.take(6) },
                    label = { Text("6-Digit Reset Code") },
                    singleLine = true,
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                OutlinedTextField(
                    value = twoFactorEntryInput,
                    onValueChange = { twoFactorEntryInput = it.take(8) },
                    label = { Text("2FA Security Code") },
                    singleLine = true,
                    enabled = !isLoading,
                    visualTransformation = if (twoFactorCodeVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { twoFactorCodeVisible = !twoFactorCodeVisible }) {
                            Icon(
                                imageVector = if (twoFactorCodeVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (twoFactorCodeVisible) "Hide 2FA code" else "Show 2FA code"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            statusMessage?.let { msg ->
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isErrorMessage) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(modifier = Modifier.height(18.dp))

            if (isTwoFactorResetMode) {
                Button(
                    onClick = {
                        val uidToFinish = pendingTwoFactorUid ?: return@Button
                        val enteredReset = twoFactorResetCodeInput.trim()
                        if (enteredReset.length != 6 || enteredReset != generatedResetCode.trim()) {
                            isErrorMessage = true
                            statusMessage = "Invalid 6-digit reset code. Please check your email."
                            return@Button
                        }
                        isLoading = true
                        db.collection("users").document(uidToFinish).set(
                            mapOf(
                                "twoFactorEnabled" to false,
                                "twoFactorCode" to "",
                                "twoFactorResetPending" to false,
                                "twoFactorResetCode" to "",
                                "updatedAt" to FieldValue.serverTimestamp()
                            ),
                            SetOptions.merge()
                        ).addOnCompleteListener {
                            isLoading = false
                            resetTwoFactorLocalState()
                            onAuthenticated(uidToFinish)
                        }
                    },
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Confirm Reset & Disable 2FA")
                }

                Spacer(modifier = Modifier.height(6.dp))
                TextButton(
                    onClick = {
                        val targetEmail = (restoredChallenge?.email ?: emailInput).trim()
                        sendPasswordResetEmail(targetEmail)
                    },
                    enabled = !isLoading
                ) {
                    Text("Reset Email Password")
                }

                TextButton(
                    onClick = {
                        isTwoFactorResetMode = false
                        twoFactorResetCodeInput = ""
                        statusMessage = "Enter your Two-Factor Authentication code."
                        isErrorMessage = false
                    },
                    enabled = !isLoading
                ) {
                    Text("Back to 2FA Code")
                }
            } else {
                Button(
                    onClick = {
                        val uidToFinish = pendingTwoFactorUid ?: return@Button
                        val enteredCode = twoFactorEntryInput.trim()
                        if (enteredCode.isEmpty() || enteredCode != expectedTwoFactorCode.trim()) {
                            isErrorMessage = true
                            statusMessage = "Invalid 2FA code. Please try again."
                            return@Button
                        }
                        resetTwoFactorLocalState()
                        onAuthenticated(uidToFinish)
                    },
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Verify & Continue")
                }

                Spacer(modifier = Modifier.height(6.dp))
                TextButton(
                    onClick = {
                        val uidForReset = pendingTwoFactorUid ?: return@TextButton
                        val targetEmail = (restoredChallenge?.email ?: emailInput).trim()
                        val code6 = (100000..999999).random().toString()
                        generatedResetCode = code6
                        twoFactorResetCodeInput = ""
                        isTwoFactorResetMode = true
                        isErrorMessage = false
                        statusMessage = if (targetEmail.isNotBlank()) {
                            "Reset code ($code6) prepared for $targetEmail. You can also send a password reset link."
                        } else {
                            "Reset code ($code6) prepared. You can also send a password reset link."
                        }
                        db.collection("users").document(uidForReset).set(
                            mapOf(
                                "twoFactorResetPending" to true,
                                "twoFactorResetCode" to code6
                            ),
                            SetOptions.merge()
                        )
                    },
                    enabled = !isLoading
                ) {
                    Text("Forgot 2FA Code?")
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            TextButton(
                onClick = {
                    val uidToClear = pendingTwoFactorUid.orEmpty()
                    if (uidToClear.isNotBlank()) {
                        db.collection("users").document(uidToClear).set(
                            mapOf(
                                "passcodeEnabled" to false,
                                "passcodeValue" to "",
                                "twoFactorResetPending" to false,
                                "twoFactorResetCode" to ""
                            ),
                            SetOptions.merge()
                        )
                    }
                    resetTwoFactorLocalState()
                    statusMessage = null
                    isErrorMessage = false
                    auth.signOut()
                },
                enabled = !isLoading
            ) {
                Text("Cancel & Sign Out")
            }
        } else {
            if (isSignUpMode) {
                OutlinedTextField(
                    value = displayNameInput,
                    onValueChange = { displayNameInput = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
            OutlinedTextField(
                value = emailInput,
                onValueChange = { emailInput = it },
                label = { Text("Email") },
                singleLine = true,
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = passwordInput,
                onValueChange = { passwordInput = it },
                label = { Text("Password") },
                singleLine = true,
                enabled = !isLoading,
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(
                            imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = if (passwordVisible) "Hide password" else "Show password"
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            statusMessage?.let { msg ->
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isErrorMessage) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = {
                    val cleanEmail = emailInput.trim()
                    val cleanPassword = passwordInput
                    if (cleanEmail.isBlank() || cleanPassword.length < 6) {
                        isErrorMessage = true
                        statusMessage = "Enter a valid email and password (at least 6 characters)."
                        return@Button
                    }
                    isLoading = true
                    statusMessage = null
                    if (isSignUpMode) {
                        val cleanName = displayNameInput.trim().ifBlank { cleanEmail.substringBefore("@") }
                        auth.createUserWithEmailAndPassword(cleanEmail, cleanPassword)
                            .addOnCompleteListener { task ->
                                if (!task.isSuccessful) {
                                    isLoading = false
                                    isErrorMessage = true
                                    statusMessage = task.exception?.localizedMessage ?: "Sign up failed."
                                    return@addOnCompleteListener
                                }
                                val user = auth.currentUser
                                val uid = user?.uid.orEmpty()
                                if (user != null) {
                                    user.updateProfile(
                                        UserProfileChangeRequest.Builder().setDisplayName(cleanName).build()
                                    )
                                    user.sendEmailVerification()
                                }
                                if (uid.isNotBlank()) {
                                    db.collection("users").document(uid).set(
                                        mapOf(
                                            "uid" to uid,
                                            "email" to cleanEmail,
                                            "displayName" to cleanName,
                                            "twoFactorEnabled" to false,
                                            "twoFactorCode" to "",
                                            "readReceiptsEnabled" to true,
                                            "updatedAt" to FieldValue.serverTimestamp()
                                        ),
                                        SetOptions.merge()
                                    )
                                }
                                auth.signOut()
                                isLoading = false
                                isErrorMessage = false
                                isSignUpMode = false
                                passwordInput = ""
                                statusMessage = "Verification link sent to $cleanEmail. Verify your email, then sign in."
                            }
                    } else {
                        auth.signInWithEmailAndPassword(cleanEmail, cleanPassword)
                            .addOnCompleteListener { task ->
                                if (!task.isSuccessful) {
                                    isLoading = false
                                    isErrorMessage = true
                                    statusMessage = task.exception?.localizedMessage ?: "Sign in failed."
                                    return@addOnCompleteListener
                                }
                                val signedInUser = auth.currentUser
                                if (signedInUser != null && signedInUser.isEmailVerified) {
                                    db.collection("users").document(signedInUser.uid).get()
                                        .addOnSuccessListener { snap ->
                                            isLoading = false
                                            val data = snap?.data.orEmpty()
                                            val tfaEnabled = (data["twoFactorEnabled"] as? Boolean) ?: false
                                            val tfaCode = (data["twoFactorCode"] as? String).orEmpty().trim()
                                            if (tfaEnabled && tfaCode.isNotEmpty()) {
                                                pendingTwoFactorUid = signedInUser.uid
                                                expectedTwoFactorCode = tfaCode
                                                twoFactorEntryInput = ""
                                                twoFactorCodeVisible = false
                                                isTwoFactorResetMode = false
                                                twoFactorResetCodeInput = ""
                                                generatedResetCode = ""
                                                isErrorMessage = false
                                                statusMessage = "Two-Factor Authentication is enabled. Enter your 2FA code."
                                            } else {
                                                onAuthenticated(signedInUser.uid)
                                            }
                                        }
                                        .addOnFailureListener {
                                            isLoading = false
                                            onAuthenticated(signedInUser.uid)
                                        }
                                } else if (signedInUser != null) {
                                    signedInUser.sendEmailVerification()
                                    auth.signOut()
                                    isLoading = false
                                    isErrorMessage = true
                                    statusMessage = "Please verify your email address before signing in."
                                } else {
                                    isLoading = false
                                }
                            }
                    }
                },
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (isLoading) "Please wait..."
                    else if (isSignUpMode) "Sign Up & Send Link"
                    else "Sign In"
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(
                    onClick = {
                        isSignUpMode = !isSignUpMode
                        statusMessage = null
                        isErrorMessage = false
                    },
                    enabled = !isLoading
                ) {
                    Text(if (isSignUpMode) "Already have an account? Sign In" else "Need an account? Sign Up")
                }
                TextButton(
                    onClick = { sendPasswordResetEmail(emailInput) },
                    enabled = !isLoading
                ) { Text("Reset Password") }
            }
        }
    }
}
