variable "environment" {
  description = "Deployment environment name"
  type        = string
  default     = "prod"
}

variable "kubeconfig_path" {
  description = "Path to the kubeconfig file"
  type        = string
  default     = "~/.kube/config"
}

