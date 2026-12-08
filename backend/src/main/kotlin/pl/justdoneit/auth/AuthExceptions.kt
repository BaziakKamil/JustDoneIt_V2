package pl.justdoneit.auth

class InvalidCredentialsException : RuntimeException("Invalid phone number or password")

class InvalidTokenException : RuntimeException("Invalid or expired refresh token")

class InvalidCurrentPasswordException : RuntimeException("Current password is incorrect")

class NewPasswordSameAsCurrentException : RuntimeException("New password must differ from current password")
