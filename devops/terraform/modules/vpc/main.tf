variable "environment" {
  type = string
}

output "vpc_id" {
  value = "vpc-${var.environment}"
}

