#include "dxbc_parser.h"
#include "dxbc_container.h"

#include "../util/util_log.h"

namespace dxbc_spv::dxbc {

static const std::array<InstructionLayout, 235> g_instructionLayouts = {{
           
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
  }} },
           
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
  }} },
             
  { },
              
  { {{
    { OperandKind::eSrcReg, ir::ScalarType::eBool },
  }} },
            
  { {{
    { OperandKind::eSrcReg, ir::ScalarType::eUnknown  },
  }} },
             
  { {{
    { OperandKind::eSrcReg, ir::ScalarType::eBool     },
    { OperandKind::eSrcReg, ir::ScalarType::eUnknown  },
  }} },
            
  { {{
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
  }} },
                
  { },
                 
  { {{
    { OperandKind::eSrcReg, ir::ScalarType::eBool },
  }} },
           
  { },
               
  { },
                
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
  }} },
                
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
  }} },
               
  { {{
    { OperandKind::eSrcReg, ir::ScalarType::eBool },
  }} },
           
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
  }} },
           
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
  }} },
           
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
  }} },
           
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
  }} },
            
  { },
            
  { },
                   
  { },
             
  { },
               
  { },
                 
  { },
          
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eBool },
    { OperandKind::eSrcReg, ir::ScalarType::eF32  },
    { OperandKind::eSrcReg, ir::ScalarType::eF32  },
  }} },
           
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
  }} },
           
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eI32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
  }} },
          
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eBool },
    { OperandKind::eSrcReg, ir::ScalarType::eF32  },
    { OperandKind::eSrcReg, ir::ScalarType::eF32  },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
  }} },
          
  { {{
    { OperandKind::eSrcReg, ir::ScalarType::eBool },
  }} },
           
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eBool   },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
  }} },
           
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eBool },
    { OperandKind::eSrcReg, ir::ScalarType::eI32  },
    { OperandKind::eSrcReg, ir::ScalarType::eI32  },
  }} },
           
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eBool },
    { OperandKind::eSrcReg, ir::ScalarType::eI32  },
    { OperandKind::eSrcReg, ir::ScalarType::eI32  },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eI32 },
    { OperandKind::eSrcReg, ir::ScalarType::eI32 },
    { OperandKind::eSrcReg, ir::ScalarType::eI32 },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eI32 },
    { OperandKind::eSrcReg, ir::ScalarType::eI32 },
    { OperandKind::eSrcReg, ir::ScalarType::eI32 },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eI32 },
    { OperandKind::eDstReg, ir::ScalarType::eI32 },
    { OperandKind::eSrcReg, ir::ScalarType::eI32 },
    { OperandKind::eSrcReg, ir::ScalarType::eI32 },
  }} },
           
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eBool },
    { OperandKind::eSrcReg, ir::ScalarType::eU32  },
    { OperandKind::eSrcReg, ir::ScalarType::eU32  },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eI32 },
    { OperandKind::eSrcReg, ir::ScalarType::eI32 },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eI32 },
    { OperandKind::eSrcReg, ir::ScalarType::eI32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eI32 },
  }} },
             
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
  }} },
          
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eSrv },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eSrv      },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
  }} },
           
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
  }} },
            
  { },
          
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eBool },
    { OperandKind::eSrcReg, ir::ScalarType::eF32  },
    { OperandKind::eSrcReg, ir::ScalarType::eF32  },
  }} },
           
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
  }} },
           
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
  }} },
           
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
  }} },
                  
  { },
           
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eUnknown  },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eBool     },
    { OperandKind::eSrcReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eUnknown  },
  }} },
           
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
  }} },
          
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eBool },
    { OperandKind::eSrcReg, ir::ScalarType::eF32  },
    { OperandKind::eSrcReg, ir::ScalarType::eF32  },
  }} },
           
  { },
           
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
  }} },
          
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
  }} },
               
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eUnknown  },
  }} },
           
  { },
            
  { {{
    { OperandKind::eSrcReg, ir::ScalarType::eBool },
  }} },
               
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
  }} },
               
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
  }} },
               
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
  }} },
              
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
  }} },
           
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
  }} },
              
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
    { OperandKind::eSrcReg, ir::ScalarType::eSrv      },
    { OperandKind::eSrcReg, ir::ScalarType::eSampler  },
  }} },
               
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
    { OperandKind::eSrcReg, ir::ScalarType::eSrv      },
    { OperandKind::eSrcReg, ir::ScalarType::eSampler  },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
  }} },
                 
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
    { OperandKind::eSrcReg, ir::ScalarType::eSrv      },
    { OperandKind::eSrcReg, ir::ScalarType::eSampler  },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
  }} },
               
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
    { OperandKind::eSrcReg, ir::ScalarType::eSrv      },
    { OperandKind::eSrcReg, ir::ScalarType::eSampler  },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
  }} },
               
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
    { OperandKind::eSrcReg, ir::ScalarType::eSrv      },
    { OperandKind::eSrcReg, ir::ScalarType::eSampler  },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
  }} },
               
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
    { OperandKind::eSrcReg, ir::ScalarType::eSrv      },
    { OperandKind::eSrcReg, ir::ScalarType::eSampler  },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
  }} },
              
  { {{
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
  }} },
              
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32 },
    { OperandKind::eDstReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
  }} },
           
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eBool },
    { OperandKind::eSrcReg, ir::ScalarType::eU32  },
    { OperandKind::eSrcReg, ir::ScalarType::eU32  },
  }} },
           
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eBool },
    { OperandKind::eSrcReg, ir::ScalarType::eU32  },
    { OperandKind::eSrcReg, ir::ScalarType::eU32  },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32 },
    { OperandKind::eDstReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
  }} },
           
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
  }} },
                   
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eImm32,  ir::ScalarType::eU32 },
    { OperandKind::eImm32,  ir::ScalarType::eU32 },
  }} },
                         
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eCbv },
    { OperandKind::eImm32,  ir::ScalarType::eU32 },
    { OperandKind::eImm32,  ir::ScalarType::eU32 },
  }} },
                  
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eSampler  },
    { OperandKind::eImm32,  ir::ScalarType::eU32      },
  }} },
                     
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eImm32,  ir::ScalarType::eU32      },
  }} },
                                    
  { },
                           
  { },
                               
  { {{
    { OperandKind::eImm32,  ir::ScalarType::eU32 },
  }} },
                
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
  }} },
                   
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eImm32,  ir::ScalarType::eU32      },
  }} },
                   
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eImm32,  ir::ScalarType::eU32      },
  }} },
                  
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
  }} },
                     
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eImm32,  ir::ScalarType::eU32      },
  }} },
                     
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eImm32,  ir::ScalarType::eU32      },
  }} },
                 
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
  }} },
                    
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eImm32,  ir::ScalarType::eU32      },
  }} },
                    
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eImm32,  ir::ScalarType::eU32      },
  }} },
                
  { {{
    { OperandKind::eImm32, ir::ScalarType::eU32 },
  }} },
                        
  { {{
    { OperandKind::eImm32, ir::ScalarType::eU32 },
    { OperandKind::eImm32, ir::ScalarType::eU32 },
    { OperandKind::eImm32, ir::ScalarType::eU32 },
  }} },
                      
  { },
                 
  { },
           
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32      },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
    { OperandKind::eSrcReg, ir::ScalarType::eSrv      },
    { OperandKind::eSrcReg, ir::ScalarType::eSampler  },
  }} },
               
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
    { OperandKind::eSrcReg, ir::ScalarType::eSrv      },
    { OperandKind::eSrcReg, ir::ScalarType::eSampler  },
  }} },
                 
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32      },
    { OperandKind::eSrcReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eU32   },
  }} },
                  
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eUnknown  },
  }} },
                 
  { },
               
  { },
                           
  { },
                   
  { },
                   
  { },
                  
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
  }} },
                 
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
  }} },
                         
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
  }} },
                     
  { {{
    { OperandKind::eImm32,  ir::ScalarType::eU32     },
    { OperandKind::eSrcReg, ir::ScalarType::eUnknown },
  }} },
               
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eUnknown  },
  }} },
                      
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
  }} },
                    
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
  }} },
                      
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
  }} },
                    
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
  }} },
                
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
    { OperandKind::eSrcReg, ir::ScalarType::eSrv      },
    { OperandKind::eSrcReg, ir::ScalarType::eSampler  },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
  }} },
                 
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
    { OperandKind::eSrcReg, ir::ScalarType::eI32      },
    { OperandKind::eSrcReg, ir::ScalarType::eSrv      },
    { OperandKind::eSrcReg, ir::ScalarType::eSampler  },
  }} },
                  
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
    { OperandKind::eSrcReg, ir::ScalarType::eI32      },
    { OperandKind::eSrcReg, ir::ScalarType::eSrv      },
    { OperandKind::eSrcReg, ir::ScalarType::eSampler  },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
  }} },
           
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
  }} },
                
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
  }} },
                
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
  }} },
             
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32 },
    { OperandKind::eDstReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
  }} },
             
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32 },
    { OperandKind::eDstReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
  }} },
                 
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
  }} },
                  
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eI32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
  }} },
                  
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eI32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
  }} },
                   
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eI32 },
    { OperandKind::eSrcReg, ir::ScalarType::eI32 },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eI32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eI32 },
  }} },
           
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
  }} },
             
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
  }} },
             
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown },
    { OperandKind::eDstReg, ir::ScalarType::eUnknown },
    { OperandKind::eSrcReg, ir::ScalarType::eBool    },
    { OperandKind::eSrcReg, ir::ScalarType::eUnknown },
    { OperandKind::eSrcReg, ir::ScalarType::eUnknown },
  }} },
                 
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown },
  }} },
                       
  { {{
    { OperandKind::eImm32, ir::ScalarType::eUnknown },
  }} },
                        
  { {{
    { OperandKind::eImm32, ir::ScalarType::eUnknown },
    { OperandKind::eImm32, ir::ScalarType::eUnknown },
  }} },
                    
  { {{
    { OperandKind::eImm32, ir::ScalarType::eUnknown },
    { OperandKind::eImm32, ir::ScalarType::eUnknown },
    { OperandKind::eImm32, ir::ScalarType::eUnknown },
  }} },
                                 
  { },
                                  
  { },
                     
  { },
                           
  { },
                              
  { },
                          
  { {{
    { OperandKind::eImm32, ir::ScalarType::eF32 },
  }} },
                                   
  { {{
    { OperandKind::eImm32, ir::ScalarType::eU32 },
  }} },
                                   
  { {{
    { OperandKind::eImm32, ir::ScalarType::eU32 },
  }} },
                      
  { {{
    { OperandKind::eImm32, ir::ScalarType::eU32 },
    { OperandKind::eImm32, ir::ScalarType::eU32 },
    { OperandKind::eImm32, ir::ScalarType::eU32 },
  }} },
                   
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUav },
    { OperandKind::eImm32,  ir::ScalarType::eU32 },
    { OperandKind::eImm32,  ir::ScalarType::eU32 },
  }} },
                 
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUav },
    { OperandKind::eImm32,  ir::ScalarType::eU32 },
  }} },
                        
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUav },
    { OperandKind::eImm32,  ir::ScalarType::eU32 },
    { OperandKind::eImm32,  ir::ScalarType::eU32 },
  }} },
                                     
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eImm32,  ir::ScalarType::eU32      },
  }} },
                                            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eImm32,  ir::ScalarType::eU32      },
    { OperandKind::eImm32,  ir::ScalarType::eU32      },
  }} },
                      
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eImm32,  ir::ScalarType::eU32 },
  }} },
                             
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eSrv },
    { OperandKind::eImm32,  ir::ScalarType::eU32 },
    { OperandKind::eImm32,  ir::ScalarType::eU32 },
  }} },
                  
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eI32      },
    { OperandKind::eSrcReg, ir::ScalarType::eUav      },
  }} },
                     
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUav      },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eUnknown  },
  }} },
             
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eUnknown  },
  }} },
                
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eUnknown  },
  }} },
                    
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eUnknown  },
  }} },
                       
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eUnknown  },
  }} },
                 
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
  }} },
                
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
  }} },
                 
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
  }} },
                      
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
  }} },
                  
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
  }} },
                  
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
  }} },
                  
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
  }} },
                  
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
  }} },
                  
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
  }} },
                      
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32 },
    { OperandKind::eDstReg, ir::ScalarType::eUav },
  }} },
                        
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32 },
    { OperandKind::eDstReg, ir::ScalarType::eUav },
  }} },
                     
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32      },
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
  }} },
                    
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32      },
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
  }} },
                   
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32      },
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
  }} },
                    
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32      },
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
  }} },
                     
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32      },
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
  }} },
                        
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32      },
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
  }} },
                     
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32      },
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
  }} },
                     
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32      },
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
  }} },
                     
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32      },
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
  }} },
                     
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32      },
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
  }} },
            
  { },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF64 },
    { OperandKind::eSrcReg, ir::ScalarType::eF64 },
    { OperandKind::eSrcReg, ir::ScalarType::eF64 },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF64 },
    { OperandKind::eSrcReg, ir::ScalarType::eF64 },
    { OperandKind::eSrcReg, ir::ScalarType::eF64 },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF64 },
    { OperandKind::eSrcReg, ir::ScalarType::eF64 },
    { OperandKind::eSrcReg, ir::ScalarType::eF64 },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF64 },
    { OperandKind::eSrcReg, ir::ScalarType::eF64 },
    { OperandKind::eSrcReg, ir::ScalarType::eF64 },
  }} },
           
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eBool },
    { OperandKind::eSrcReg, ir::ScalarType::eF64  },
    { OperandKind::eSrcReg, ir::ScalarType::eF64  },
  }} },
           
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eBool },
    { OperandKind::eSrcReg, ir::ScalarType::eF64  },
    { OperandKind::eSrcReg, ir::ScalarType::eF64  },
  }} },
           
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eBool },
    { OperandKind::eSrcReg, ir::ScalarType::eF64  },
    { OperandKind::eSrcReg, ir::ScalarType::eF64  },
  }} },
           
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eBool },
    { OperandKind::eSrcReg, ir::ScalarType::eF64  },
    { OperandKind::eSrcReg, ir::ScalarType::eF64  },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF64 },
    { OperandKind::eSrcReg, ir::ScalarType::eF64 },
  }} },
             
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF64  },
    { OperandKind::eSrcReg, ir::ScalarType::eBool },
    { OperandKind::eSrcReg, ir::ScalarType::eF64  },
    { OperandKind::eSrcReg, ir::ScalarType::eF64  },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF64 },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF64 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
  }} },
                   
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eI32 },
  }} },
                       
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
  }} },
                    
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF32 },
  }} },
                          
  { {{
    { OperandKind::eImm32, ir::ScalarType::eU32 },
  }} },
             
  { },
                  
  { },
                         
  { },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF64 },
    { OperandKind::eSrcReg, ir::ScalarType::eF64 },
    { OperandKind::eSrcReg, ir::ScalarType::eF64 },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF64 },
    { OperandKind::eSrcReg, ir::ScalarType::eF64 },
    { OperandKind::eSrcReg, ir::ScalarType::eF64 },
    { OperandKind::eSrcReg, ir::ScalarType::eF64 },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF64 },
    { OperandKind::eSrcReg, ir::ScalarType::eF64 },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eI32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF64 },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eU32 },
    { OperandKind::eSrcReg, ir::ScalarType::eF64 },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF64 },
    { OperandKind::eSrcReg, ir::ScalarType::eI32 },
  }} },
            
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eF64 },
    { OperandKind::eSrcReg, ir::ScalarType::eU32 },
  }} },
                         
  { },
                
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eDstReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
    { OperandKind::eSrcReg, ir::ScalarType::eSrv      },
    { OperandKind::eSrcReg, ir::ScalarType::eSampler  },
  }} },
                 
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eDstReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
    { OperandKind::eSrcReg, ir::ScalarType::eSrv      },
    { OperandKind::eSrcReg, ir::ScalarType::eSampler  },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
  }} },
                  
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eDstReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
    { OperandKind::eSrcReg, ir::ScalarType::eI32      },
    { OperandKind::eSrcReg, ir::ScalarType::eSrv      },
    { OperandKind::eSrcReg, ir::ScalarType::eSampler  },
  }} },
                   
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eDstReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
    { OperandKind::eSrcReg, ir::ScalarType::eI32      },
    { OperandKind::eSrcReg, ir::ScalarType::eSrv      },
    { OperandKind::eSrcReg, ir::ScalarType::eSampler  },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
  }} },
           
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eDstReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eUnknown  },
  }} },
             
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eDstReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eSrv      },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
  }} },
                   
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eDstReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eUav      },
  }} },
              
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eDstReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eI32      },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
  }} },
                     
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eDstReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eUnknown  },
  }} },
                
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eDstReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
    { OperandKind::eSrcReg, ir::ScalarType::eSrv      },
    { OperandKind::eSrcReg, ir::ScalarType::eSampler  },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
  }} },
                  
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eDstReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
    { OperandKind::eSrcReg, ir::ScalarType::eSrv      },
    { OperandKind::eSrcReg, ir::ScalarType::eSampler  },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
  }} },
                    
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eDstReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
    { OperandKind::eSrcReg, ir::ScalarType::eSrv      },
    { OperandKind::eSrcReg, ir::ScalarType::eSampler  },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
  }} },
                     
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eDstReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
    { OperandKind::eSrcReg, ir::ScalarType::eSrv      },
    { OperandKind::eSrcReg, ir::ScalarType::eSampler  },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
  }} },
                     
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eDstReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
    { OperandKind::eSrcReg, ir::ScalarType::eSrv      },
    { OperandKind::eSrcReg, ir::ScalarType::eSampler  },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
  }} },
                     
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eUnknown  },
    { OperandKind::eDstReg, ir::ScalarType::eU32      },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
    { OperandKind::eSrcReg, ir::ScalarType::eSrv      },
    { OperandKind::eSrcReg, ir::ScalarType::eSampler  },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
    { OperandKind::eSrcReg, ir::ScalarType::eF32      },
  }} },
                              
  { {{
    { OperandKind::eDstReg, ir::ScalarType::eBool },
    { OperandKind::eSrcReg, ir::ScalarType::eU32  },
  }} },
}};


const InstructionLayout* getInstructionLayout(OpCode op) {
  auto index = uint32_t(op);

  return index < g_instructionLayouts.size()
    ? &g_instructionLayouts[index]
    : nullptr;
}




ShaderInfo::ShaderInfo(util::ByteReader& reader) {
  if (!reader.read(m_versionToken) ||
      !reader.read(m_lengthToken))
    resetOnError();
}


bool ShaderInfo::write(util::ByteWriter& writer) const {
  return writer.write(m_versionToken) &&
         writer.write(m_lengthToken);
}


void ShaderInfo::resetOnError() {
  *this = ShaderInfo();
}




OpToken::OpToken(util::ByteReader& reader) {
  if (!reader.read(m_token)) {
    Logger::err("Failed to read opcode token.");
    return;
  }

  if (isCustomData()) {
                                                 
    if (!reader.read(m_length)) {
      Logger::err("Failed to read custom data length token.");
      resetOnError();
      return;
    }
  } else {
                              
    uint32_t dword = m_token;

    while (dword & ExtendedTokenBit) {
      if (!reader.read(dword)) {
        Logger::err("Failed to read extended opcode token.");
        resetOnError();
        return;
      }

                                       
      auto kind = extractExtendedOpcodeType(dword);
      auto data = extractExtendedOpcodePayload(dword);

      switch (kind) {
        case ExtendedOpcodeType::eSampleControls:
          m_sampleControls = SampleControlToken(data);
          break;

        case ExtendedOpcodeType::eResourceDim:
          m_resourceDim = ResourceDimToken(data);
          break;

        case ExtendedOpcodeType::eResourceReturnType:
          m_resourceType = ResourceTypeToken(data);
          break;

        default:
          Logger::err("Unhandled extended opcode token ", uint32_t(kind));
          break;
      }
    }
  }
}


bool OpToken::write(util::ByteWriter& writer) const {
  util::small_vector<uint32_t, 4u> tokens = { };
  tokens.push_back(m_token);

                           
  if (m_sampleControls)
    tokens.push_back(m_sampleControls.asToken());

  if (m_resourceDim)
    tokens.push_back(m_resourceDim.asToken());

  if (m_resourceType)
    tokens.push_back(m_resourceType.asToken());

                                   
  for (size_t i = 0u; i + 1u < tokens.size(); i++)
    tokens[i] |= ExtendedTokenBit;

                             
  for (const auto& dw : tokens) {
    if (!writer.write(dw))
      return false;
  }

  return true;
}


void OpToken::resetOnError() {
  m_token = 0u;
}




Operand::Operand(util::ByteReader& reader, const OperandInfo& info, Instruction& op)
: Operand(info, RegisterType::eImm32, ComponentCount::e1Component) {
                                                                              
                                                                       
  if (info.kind == OperandKind::eImm32) {
    if (!reader.read(m_imm[0u])) {
      Logger::err("Failed to read literal operand");
      resetOnError();
    }

    return;
  }

                                                                  
  if (!reader.read(m_token)) {
    Logger::err("Failed to read operand token");
    resetOnError();
    return;
  }

                              
  uint32_t dword = m_token;

  while (dword & ExtendedTokenBit) {
    if (!reader.read(dword)) {
      Logger::err("Failed to read extended operand token");
      resetOnError();
      return;
    }

                              
    auto kind = extractExtendedOperandType(dword);

    switch (kind) {
      case ExtendedOperandType::eModifiers:
        m_modifiers = OperandModifiers(dword);
        break;

      default:
        Logger::err("Unhandled extended operand token: ", uint32_t(kind));
        break;
    }
  }

                                                                           
  auto type = getRegisterType();

  if (type == RegisterType::eImm32 || type == RegisterType::eImm64) {
    uint32_t dwordCount = 0u;

    switch (getComponentCount()) {
      case ComponentCount::e1Component:
        dwordCount = type == RegisterType::eImm64 ? 2u : 1u;
        break;

      case ComponentCount::e4Component:
        dwordCount = 4u;
        break;

      default:
        Logger::err("Unhandled component count for immediate: ", uint32_t(getComponentCount()));
        break;
    }

    for (uint32_t i = 0u; i < dwordCount; i++) {
      if (!reader.read(m_imm[i])) {
        Logger::err("Failed to read immediate value");
        resetOnError();
        return;
      }
    }
  } else {
    for (uint32_t i = 0u; i < getIndexDimensions(); i++) {
      auto kind = getIndexType(i);

                                      
      uint32_t absoluteDwords = 0u;

      switch (kind) {
        case IndexType::eImm32:
        case IndexType::eImm32PlusRelative:
          absoluteDwords = 1u;
          break;

        case IndexType::eImm64:
        case IndexType::eImm64PlusRelative:
          Logger::err("64-bit indexing not supported");
          absoluteDwords = 2u;
          break;

        case IndexType::eRelative:
          break;

        default:
          Logger::err("Unhandled index type: ", uint32_t(kind));
          break;
      }

      if (absoluteDwords) {
        bool success = reader.read(m_imm[i]);

        if (absoluteDwords > 1u)
          success = success && reader.skip((absoluteDwords - 1u) * sizeof(uint32_t));

        if (!success) {
          Logger::err("Failed to read absolute index");
          resetOnError();
          return;
        }
      }

                                                                            
                                                                           
                                                
      if (hasRelativeIndexing(kind)) {
        OperandInfo indexInfo = { };
        indexInfo.kind = OperandKind::eIndex;
        indexInfo.type = ir::ScalarType::eU32;

        Operand index(reader, indexInfo, op);

        if (!index) {
          resetOnError();
          return;
        }

        m_idx[i] = op.addOperand(std::move(index));
      }
    }
  }
}


WriteMask Operand::getWriteMask() const {
  auto count = getComponentCount();

                                                    
  if (count == ComponentCount::e4Component) {
    auto mode = getSelectionMode();

    if (mode == SelectionMode::eMask)
      return WriteMask(util::bextract(m_token, 4u, 4u));

    if (mode == SelectionMode::eSelect1)
      return WriteMask(1u << util::bextract(m_token, 4u, 2u));

    Logger::err("Unhandled selection mode: ", uint32_t(mode));
    return WriteMask();
  }

                       
  if (count == ComponentCount::e1Component)
    return ComponentBit::eX;

  if (count != ComponentCount::e0Component)
    Logger::err("Unhandled component count: ", uint32_t(count));

  return WriteMask();
}


Swizzle Operand::getSwizzle() const {
  auto count = getComponentCount();

                                                    
  if (count == ComponentCount::e4Component) {
    auto mode = getSelectionMode();

    if (mode == SelectionMode::eSwizzle)
      return Swizzle(util::bextract(m_token, 4u, 8u));

    if (mode == SelectionMode::eSelect1) {
      auto c = Component(util::bextract(m_token, 4u, 2u));
      return Swizzle(c, c, c, c);
    }

    Logger::err("Unhandled selection mode for swizzle: ", uint32_t(mode));
    return Swizzle::identity();
  }

                       
  if (count == ComponentCount::e1Component)
    return Swizzle();

  Logger::err("Unhandled coponent count: ", uint32_t(count));
  return Swizzle();
}


Operand& Operand::setWriteMask(WriteMask mask) {
  dxbc_spv_assert(getComponentCount() == ComponentCount::e4Component);

  m_token = util::binsert(m_token, uint32_t(uint8_t(mask)), 4u, 4u);
  return setSelectionMode(SelectionMode::eMask);
}


Operand& Operand::setSwizzle(Swizzle swizzle) {
  dxbc_spv_assert(getComponentCount() == ComponentCount::e4Component);

  m_token = util::binsert(m_token, uint32_t(uint8_t(swizzle)), 4u, 8u);
  return setSelectionMode(SelectionMode::eSwizzle);
}


Operand& Operand::setComponent(Component component) {
  dxbc_spv_assert(getComponentCount() == ComponentCount::e4Component);

  m_token = util::binsert(m_token, uint32_t(component), 4u, 2u);
  return setSelectionMode(SelectionMode::eSelect1);
}


Operand& Operand::setIndex(uint32_t dim, uint32_t absolute, uint32_t relative) {
  dxbc_spv_assert(dim < getIndexDimensions());

  bool hasAbsolute = absolute != 0u;
  bool hasRelative = relative < -1u;

  auto type = hasRelative
    ? (hasAbsolute ? IndexType::eImm32PlusRelative : IndexType::eRelative)
    : IndexType::eImm32;

  m_token = util::binsert(m_token, uint32_t(type), 22u + 3u * dim, 3u);

  m_imm[dim] = absolute;
  m_idx[dim] = uint8_t(relative);
  return *this;
}


Operand& Operand::addIndex(uint32_t absolute, uint32_t relative) {
  uint32_t dim = getIndexDimensions();

  return setIndexDimensions(dim + 1u).setIndex(dim, absolute, relative);
}


bool Operand::write(util::ByteWriter& writer, const Instruction& op) const {
  if (m_info.kind == OperandKind::eImm32) {
                              
    dxbc_spv_assert(getRegisterType() == RegisterType::eImm32);

    return writer.write(getImmediate<uint32_t>(0u));
  } else {
                                         
    util::small_vector<uint32_t, 2u> tokens;
    tokens.push_back(m_token);

    if (m_modifiers) {
      tokens.back() |= ExtendedTokenBit;
      tokens.push_back(uint32_t(m_modifiers));
    }

    for (const auto& e : tokens) {
      if (!writer.write(e))
        return false;
    }

                             
    for (uint32_t i = 0u; i < getIndexDimensions(); i++) {
      auto type = getIndexType(i);

      if (hasAbsoluteIndexing(type)) {
        if (!writer.write(getIndex(i)))
          return false;
      }

      if (hasRelativeIndexing(type)) {
        const auto& operand = op.getRawOperand(getIndexOperand(i));

        if (!operand.write(writer, op))
          return false;
      }
    }

    return true;
  }
}


Operand& Operand::setSelectionMode(SelectionMode mode) {
  dxbc_spv_assert(getComponentCount() == ComponentCount::e4Component);

  m_token = util::binsert(m_token, uint32_t(mode), 2u, 2u);
  return *this;
}


void Operand::resetOnError() {
  m_token = 0u;
}


ExtendedOperandType Operand::extractExtendedOperandType(uint32_t token) {
  return ExtendedOperandType(util::bextract(token, 0u, 6u));
}



Instruction::Instruction(util::ByteReader& reader, const ShaderInfo& info) {
                                                     
  auto tokenReader = util::ByteReader(reader);
  OpToken token(tokenReader);

  if (!token)
    return;

  auto byteSize = token.getLength() * sizeof(uint32_t);

  if (!byteSize) {
    Logger::err("Invalid instruction length:", token.getLength());
    return;
  }

                                                                    
  tokenReader = reader.getRangeRelative(0u, byteSize);

  if (!tokenReader) {
    Logger::err("Invalid instruction length: ", token.getLength());
    return;
  }

                                                    
  reader.skip(byteSize);

                                                     
  m_token = OpToken(tokenReader);

                                                 
                                                 
  auto layout = getLayout(info);

  for (auto& operandInfo : layout.operands) {
    Operand operand(tokenReader, operandInfo, *this);

    if (!operand) {
      resetOnError();
      return;
    }

    addOperand(operand);
  }

                                        
  if (m_token.isCustomData()) {
    m_customData.resize(tokenReader.getRemaining() / sizeof(uint32_t));

    for (auto& t : m_customData) {
      if (!tokenReader.read(t))
        Logger::err("Failed to read custom data blob.");
    }

  }

                                                                      
                                                                      
                             
  while (tokenReader.getRemaining()) {
    uint32_t dword = 0u;

    if (!tokenReader.read(dword))
      Logger::err("Operand token size not aligned to dwords.");

    Operand operand({ OperandKind::eExtra, ir::ScalarType::eU32 }, RegisterType::eImm32, ComponentCount::e1Component);
    operand.setImmediate(0u, dword);
    addOperand(operand);
  }
}


uint32_t Instruction::addOperand(const Operand& operand) {
  uint8_t index = uint8_t(m_operands.size());
  m_operands.push_back(operand);

  switch (operand.getInfo().kind) {
    case OperandKind::eSrcReg: m_srcOperands.push_back(index); break;
    case OperandKind::eDstReg: m_dstOperands.push_back(index); break;
    case OperandKind::eImm32:  m_immOperands.push_back(index); break;
    case OperandKind::eExtra:  m_extraOperands.push_back(index); break;
    case OperandKind::eNone:   dxbc_spv_unreachable();
    case OperandKind::eIndex:  break;
  }

  return index;
}


InstructionLayout Instruction::getLayout(const ShaderInfo& info) const {
  auto layout = getInstructionLayout(m_token.getOpCode());

  if (!layout) {
    Logger::err("No layout known for opcode: ", m_token.getOpCode());
    return InstructionLayout();
  }

                                                       
  auto result = *layout;
  auto [major, minor] = info.getVersion();

  if (major != 5u || minor != 1u) {
    switch (m_token.getOpCode()) {
      case OpCode::eDclConstantBuffer:
        result.operands.pop_back();
        result.operands.pop_back();
        break;

      case OpCode::eDclSampler:
      case OpCode::eDclResource:
      case OpCode::eDclResourceRaw:
      case OpCode::eDclResourceStructured:
      case OpCode::eDclUavTyped:
      case OpCode::eDclUavRaw:
      case OpCode::eDclUavStructured:
        result.operands.pop_back();
        break;

      default:
        break;
    }
  }

  for (size_t i = 0u; i < m_extraOperands.size(); i++)
    result.operands.push_back({ OperandKind::eExtra, ir::ScalarType::eU32 });

  return result;
}


bool Instruction::write(util::ByteWriter& writer, const ShaderInfo& info) const {
  auto offset = writer.moveToEnd();

                                                            
  auto token = m_token;

  if (!token.write(writer))
    return false;

  if (token.isCustomData()) {
    auto [data, size] = getCustomData();
    writer.write(size * 4u, reinterpret_cast<const uint8_t*>(data));
    return true;
  }

                     
  auto layout = getLayout(info);

  uint32_t nDst = 0u;
  uint32_t nSrc = 0u;
  uint32_t nImm = 0u;
  uint32_t nExtra = 0u;

  for (const auto& operandInfo : layout.operands) {
    const auto* operand = [&] () -> const Operand* {
      switch (operandInfo.kind) {
        case OperandKind::eNone:
        case OperandKind::eIndex:  break;
        case OperandKind::eDstReg: return nDst < getDstCount() ? &getDst(nDst++) : nullptr;
        case OperandKind::eSrcReg: return nSrc < getSrcCount() ? &getSrc(nSrc++) : nullptr;
        case OperandKind::eImm32:  return nImm < getImmCount() ? &getImm(nImm++) : nullptr;
        case OperandKind::eExtra:  return nExtra < getExtraCount() ? &getExtra(nExtra++) : nullptr;
      }

      return nullptr;
    } ();

    if (!operand) {
      Logger::err("Missing operands for instruction ", token.getOpCode());
      return false;
    }

    if (!operand->write(writer, *this))
      return false;
  }

                                                 
  auto byteCount = writer.moveToEnd() - offset;
  token.setLength(byteCount / sizeof(uint32_t));

  writer.moveTo(offset);

  if (!token.write(writer))
    return false;

  writer.moveToEnd();
  return true;
}


void Instruction::resetOnError() {
  m_token = OpToken();
}




Parser::Parser(util::ByteReader reader) {
  ChunkHeader header(reader);
  ShaderInfo info(reader);

  size_t tokenSize = info.getDwordCount() * sizeof(uint32_t);

  if (header.size < tokenSize) {
    Logger::err(header.tag, " chunk too small, expected ", tokenSize, " bytes, got ", header.size);
    return;
  }

                                               
  m_reader = reader.getRange(sizeof(header), tokenSize);
  m_info = ShaderInfo(m_reader);
}


Instruction Parser::parseInstruction() {
  return Instruction(m_reader, m_info);
}




Builder::Builder(ShaderType type, uint32_t major, uint32_t minor)
: m_info(type, major, minor, 0u) {

}


Builder::~Builder() {

}


void Builder::add(Instruction ins) {
  m_instructions.push_back(std::move(ins));
}


bool Builder::write(util::ByteWriter& writer) const {
                                                               
  auto chunkOffset = writer.moveToEnd();

  ChunkHeader chunkHeader = { };
  chunkHeader.tag = m_info.getVersion().first >= 5
    ? util::FourCC("SHEX")
    : util::FourCC("SHDR");

  if (!chunkHeader.write(writer))
    return false;

                              
  auto dataOffset = writer.moveToEnd();

  if (!m_info.write(writer))
    return false;

                         
  for (const auto& e : m_instructions) {
    if (!e.write(writer, m_info))
      return false;
  }

                                                             
  auto finalOffset = writer.moveToEnd();

  writer.moveTo(chunkOffset);
  chunkHeader.size = finalOffset - dataOffset;

  if (!chunkHeader.write(writer))
    return false;

                           
  writer.moveTo(dataOffset);

  auto info = m_info;
  info.setDwordCount(chunkHeader.size / sizeof(uint32_t));

  if (!info.write(writer))
    return false;

  return true;
}




std::ostream& operator << (std::ostream& os, ShaderType type) {
  switch (type) {
    case ShaderType::ePixel:    return os << "ps";
    case ShaderType::eVertex:   return os << "vs";
    case ShaderType::eGeometry: return os << "gs";
    case ShaderType::eHull:     return os << "hs";
    case ShaderType::eDomain:   return os << "ds";
    case ShaderType::eCompute:  return os << "cs";
  }

  return os << "ShaderType(" << uint32_t(type) << ")";
}


std::ostream& operator << (std::ostream& os, const ShaderInfo& info) {
  auto [major, minor] = info.getVersion();
  return os << info.getType() << "_" << major << "_" << minor << " (" << info.getDwordCount() << " tok)";
}

}
