#pragma once

#include "../ir/ir.h"

namespace dxbc_spv::spirv {

                                 
struct DescriptorBinding {
  uint32_t set = 0u;;
  uint32_t binding = 0u;
};


                                                                          
  
                                                                           
                                                                         
                              
class ResourceMapping {

public:

  virtual ~ResourceMapping();

                                                                   
  virtual DescriptorBinding mapDescriptor(
        ir::ScalarType          type,
        uint32_t                regSpace,
        uint32_t                regIndex) = 0;

                                                             
                                                                   
  virtual uint32_t mapPushData(
        ir::ShaderStageMask     stages) = 0;

};


                                                      
class BasicResourceMapping : public ResourceMapping {

public:

  BasicResourceMapping();

  ~BasicResourceMapping();

  DescriptorBinding mapDescriptor(
        ir::ScalarType          type,
        uint32_t                regSpace,
        uint32_t                regIndex) override;

  uint32_t mapPushData(
        ir::ShaderStageMask     stages) override;

private:

  uint32_t m_descriptorIndex = 0u;

};

}
