variable "environment" {
  type = string
}

variable "bucket_name" {
  type = string
}

output "bucket_id" {
  value = var.bucket_name
}

