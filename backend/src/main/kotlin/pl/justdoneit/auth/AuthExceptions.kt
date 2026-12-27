package pl.justdoneit.auth

import org.springframework.http.HttpStatus
import pl.justdoneit.shared.ApiException

class InvalidCredentialsException : ApiException(
    status = HttpStatus.UNAUTHORIZED,
    code = AuthErrorCodes.INVALID_CREDENTIALS,
    message = "Invalid username or password"
)

class InvalidTokenException : ApiException(
    status = HttpStatus.UNAUTHORIZED,
    code = AuthErrorCodes.INVALID_TOKEN,
    message = "Invalid or expired refresh token"
)

class InvalidCurrentPasswordException : ApiException(
    status = HttpStatus.BAD_REQUEST,
    code = AuthErrorCodes.INVALID_CURRENT_PASSWORD,
    message = "Current password is incorrect"
)

class NewPasswordSameAsCurrentException : ApiException(
    status = HttpStatus.BAD_REQUEST,
    code = AuthErrorCodes.NEW_PASSWORD_SAME_AS_CURRENT,
    message = "New password must differ from current password"
)

class InvalidPasswordResetCodeException : ApiException(
    status = HttpStatus.BAD_REQUEST,
    code = AuthErrorCodes.INVALID_RESET_CODE,
    message = "Invalid or expired password reset code"
)
