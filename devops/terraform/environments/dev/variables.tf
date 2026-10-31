variable "environment" {
  description = "Deployment environment name"
  type        = string
  default     = "dev"
}

variable "kubeconfig_path" {
  description = "Path to the kubeconfig file"
  type        = string
  default     = "~/.kube/config"
}

