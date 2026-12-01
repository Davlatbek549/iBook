package com.example.dz.presentation.profile.change_email

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dz.designsystem.components.organic.OrganicBackButton
import com.example.dz.designsystem.components.organic.OrganicButton
import com.example.dz.designsystem.components.organic.OrganicCodeField
import com.example.dz.designsystem.components.organic.OrganicField
import com.example.dz.designsystem.components.organic.OrganicHelperText
import com.example.dz.designsystem.theme.OrganicColors
import com.example.dz.designsystem.theme.OrganicSize
import com.example.dz.designsystem.theme.organicBodyFontFamily
import com.example.dz.designsystem.theme.organicHeadingFontFamily
import com.example.dz.presentation.auth.verification.VERIFICATION_CODE_LENGTH
import dz.shared.generated.resources.Res
import dz.shared.generated.resources.auth_back
import dz.shared.generated.resources.auth_email_placeholder
import dz.shared.generated.resources.auth_nothing_arrived
import dz.shared.generated.resources.auth_password_placeholder
import dz.shared.generated.resources.auth_resend_code
import dz.shared.generated.resources.auth_resend_in
import dz.shared.generated.resources.auth_sending_code
import dz.shared.generated.resources.auth_show
import dz.shared.generated.resources.ce_code_copy_prefix
import dz.shared.generated.resources.ce_code_title
import dz.shared.generated.resources.ce_confirm
import dz.shared.generated.resources.ce_confirming
import dz.shared.generated.resources.ce_copy_prefix
import dz.shared.generated.resources.ce_new_email_label
import dz.shared.generated.resources.ce_password_hint
import dz.shared.generated.resources.ce_password_label
import dz.shared.generated.resources.ce_send
import dz.shared.generated.resources.ce_sending
import dz.shared.generated.resources.ce_title
import org.jetbrains.compose.resources.stringResource

/**
 * Laid out like the sign-up code screen — back arrow, heading, copy naming the address, then the
 * fields — so changing an email reads as the same kind of step the reader took to confirm one.
 */
@Composable
fun ChangeEmailScreen(
    uiState: ChangeEmailUiState = ChangeEmailUiState(),
    onEvent: (ChangeEmailEvent) -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OrganicColors.bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(start = OrganicSize.authGutter, end = OrganicSize.authGutter, top = 18.dp, bottom = 30.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        OrganicBackButton(
            onClick = { onEvent(ChangeEmailEvent.BackClicked) },
            contentDescription = stringResource(Res.string.auth_back),
        )
        when (uiState.step) {
            ChangeEmailStep.Address -> AddressStep(uiState, onEvent)
            ChangeEmailStep.Code -> CodeStep(uiState, onEvent)
        }
    }
}

@Composable
private fun AddressStep(uiState: ChangeEmailUiState, onEvent: (ChangeEmailEvent) -> Unit) {
    val focusManager = LocalFocusManager.current
    val send = {
        focusManager.clearFocus()
        onEvent(ChangeEmailEvent.SendCodeClicked)
    }

    Heading(
        title = stringResource(Res.string.ce_title),
        prefix = stringResource(Res.string.ce_copy_prefix),
        email = uiState.currentEmail,
    )

    OrganicField(
        value = uiState.newEmail,
        onValueChange = { onEvent(ChangeEmailEvent.NewEmailChanged(it)) },
        placeholder = stringResource(Res.string.auth_email_placeholder),
        label = stringResource(Res.string.ce_new_email_label),
        isError = uiState.emailError != null,
        errorMessage = uiState.emailError,
        enabled = !uiState.isSending,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Email,
            imeAction = if (uiState.asksPassword) ImeAction.Next else ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(
            onNext = { focusManager.moveFocus(FocusDirection.Down) },
            onDone = { send() },
        ),
    )

    if (uiState.asksPassword) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OrganicField(
                value = uiState.password,
                onValueChange = { onEvent(ChangeEmailEvent.PasswordChanged(it)) },
                placeholder = stringResource(Res.string.auth_password_placeholder),
                label = stringResource(Res.string.ce_password_label),
                isPassword = true,
                isError = uiState.passwordError != null,
                errorMessage = uiState.passwordError,
                showLabel = stringResource(Res.string.auth_show),
                enabled = !uiState.isSending,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { send() }),
            )
            if (uiState.passwordError == null) OrganicHelperText(stringResource(Res.string.ce_password_hint))
        }
    }

    ErrorText(uiState.errorMessage)

    OrganicButton(
        text = stringResource(if (uiState.isSending) Res.string.ce_sending else Res.string.ce_send),
        onClick = send,
        enabled = uiState.canSend,
        isBusy = uiState.isSending,
    )
}

@Composable
private fun CodeStep(uiState: ChangeEmailUiState, onEvent: (ChangeEmailEvent) -> Unit) {
    val body = organicBodyFontFamily()

    Heading(
        title = stringResource(Res.string.ce_code_title),
        prefix = stringResource(Res.string.ce_code_copy_prefix),
        email = uiState.sentTo,
    )

    OrganicCodeField(
        code = uiState.code,
        onCodeChange = { onEvent(ChangeEmailEvent.CodeChanged(it)) },
        length = VERIFICATION_CODE_LENGTH,
        isError = uiState.errorMessage != null,
        onComplete = { onEvent(ChangeEmailEvent.ConfirmClicked) },
    )

    Text(
        text = buildAnnotatedString {
            append(stringResource(Res.string.auth_nothing_arrived))
            append(" ")
            when {
                uiState.isSending -> append(stringResource(Res.string.auth_sending_code))
                uiState.canResend ->
                    withStyle(SpanStyle(color = OrganicColors.accent700, fontWeight = FontWeight.SemiBold)) {
                        append(stringResource(Res.string.auth_resend_code))
                    }
                else -> {
                    append(stringResource(Res.string.auth_resend_in))
                    withStyle(SpanStyle(color = OrganicColors.accent700, fontWeight = FontWeight.Bold)) {
                        append(uiState.countdown)
                    }
                }
            }
        },
        modifier = Modifier
            .clickable(enabled = uiState.canResend) { onEvent(ChangeEmailEvent.ResendClicked) }
            .padding(vertical = 4.dp),
        fontFamily = body,
        fontSize = 14.sp,
        color = OrganicColors.neutral700,
    )

    ErrorText(uiState.errorMessage)

    OrganicButton(
        text = stringResource(if (uiState.isConfirming) Res.string.ce_confirming else Res.string.ce_confirm),
        onClick = { onEvent(ChangeEmailEvent.ConfirmClicked) },
        enabled = uiState.isComplete && !uiState.isSending,
        isBusy = uiState.isConfirming,
    )
}

/** The heading and a line of copy that names [email] in bold, so a typo is caught by eye. */
@Composable
private fun Heading(title: String, prefix: String, email: String) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = title,
            fontFamily = organicHeadingFontFamily(),
            fontSize = 30.sp,
            lineHeight = 34.5.sp,
            color = OrganicColors.text,
        )
        Text(
            text = buildAnnotatedString {
                append(prefix)
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = OrganicColors.text)) { append(email) }
                append(".")
            },
            fontFamily = organicBodyFontFamily(),
            fontSize = 15.sp,
            lineHeight = 24.sp,
            color = OrganicColors.neutral700,
        )
    }
}

@Composable
private fun ErrorText(message: String?) {
    message ?: return
    Text(
        text = message,
        fontFamily = organicBodyFontFamily(),
        fontSize = 13.sp,
        lineHeight = 19.sp,
        color = OrganicColors.danger,
    )
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun ChangeEmailScreenPreview() {
    ChangeEmailScreen(ChangeEmailUiState(currentEmail = "amelia@example.com"))
}
