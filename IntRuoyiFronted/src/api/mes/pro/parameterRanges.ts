export type ParameterValidationMode = 'REFERENCE' | 'REQUIRED'

export interface DeviceParameterRange {
  productSpecification?: string
  lowerLimit?: number
  upperLimit?: number
}

export interface DeviceParameterRanges {
  validationMode?: ParameterValidationMode | null
  ranges?: DeviceParameterRange[] | null
}
