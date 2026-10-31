terraform {
  required_version = ">= 1.5.0"
  required_providers {
    kubernetes = {
      source  = "hashicorp/kubernetes"
      version = "~> 2.30"
    }
    helm = {
      source  = "hashicorp/helm"
      version = "~> 2.13"
    }
  }
}

provider "kubernetes" {
  config_path = var.kubeconfig_path
}

provider "helm" {
  kubernetes {
    config_path = var.kubeconfig_path
  }
}

module "storage" {
  source      = "../../modules/storage"
  environment = var.environment
  bucket_name = "sfa-videos-${var.environment}"
}

module "databases" {
  source      = "../../modules/databases"
  environment = var.environment
}

