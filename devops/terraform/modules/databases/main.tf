variable "environment" {
  type = string
}

output "db_host" {
  value = "postgres-${var.environment}.internal"
}

