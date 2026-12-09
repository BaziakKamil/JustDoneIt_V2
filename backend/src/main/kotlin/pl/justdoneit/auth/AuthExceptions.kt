package pl.justdoneit.auth

import org.springframework.http.HttpStatus
import pl.justdoneit.shared.ApiException
import pl.justdoneit.shared.ErrorCodes

class InvalidCredentialsException : ApiException(
    status = HttpStatus.UNAUTHORIZED,
    code = ErrorCodes.INVALID_CREDENTIALS,
    message = "Invalid phone number or password"
)

class InvalidTokenException : ApiException(
    status = HttpStatus.UNAUTHORIZED,
    code = ErrorCodes.INVALID_TOKEN,
    message = "Invalid or expired refresh token"
)

class InvalidCurrentPasswordException : ApiException(
    status = HttpStatus.BAD_REQUEST,
    code = ErrorCodes.INVALID_CURRENT_PASSWORD,
    message = "Current password is incorrect"
)

class NewPasswordSameAsCurrentException : ApiException(
    status = HttpStatus.BAD_REQUEST,
    code = ErrorCodes.NEW_PASSWORD_SAME_AS_CURRENT,
    message = "New password must differ from current password"
)
