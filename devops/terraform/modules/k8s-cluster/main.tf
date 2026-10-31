variable "environment" {
  type = string
}

output "cluster_name" {
  value = "sfa-cluster-${var.environment}"
}

